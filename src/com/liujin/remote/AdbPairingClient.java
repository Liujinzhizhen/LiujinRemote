package com.liujin.remote;

import java.io.Closeable;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.lang.reflect.Method;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import android.util.Log;

import javax.net.ssl.SSLSocket;
import moe.shizuku.manager.adb.PairingContext;
import org.lsposed.hiddenapibypass.HiddenApiBypass;

/**
 * Android 11+ wireless debugging pairing protocol, equivalent to the
 * user-facing flow in Shizuku. It must be run while the system's "Pair device
 * with pairing code" dialog is showing the 6-digit code.
 */
final class AdbPairingClient implements Closeable {
    static {
        System.loadLibrary("adb");
    }

    private final int port;
    private final String code;
    private final AdbKey key;
    private Socket socket;
    private DataInputStream in;
    private DataOutputStream out;
    private PairingContext context;

    AdbPairingClient(int port, String code, AdbKey key) {
        this.port = port;
        this.code = code;
        this.key = key;
    }

    boolean pair() throws Exception {
        Socket raw = new Socket();
        socket = raw;
        raw.connect(new InetSocketAddress("127.0.0.1", port), 12000);
        raw.setTcpNoDelay(true);
        raw.setSoTimeout(15000);
        SSLSocket ssl = (SSLSocket) key.sslContext().getSocketFactory()
                .createSocket(raw, "127.0.0.1", port, true);
        ssl.setSoTimeout(15000);
        Log.i("LiujinAdbPairing", "pairing TLS handshake to port " + port);
        ssl.startHandshake();
        in = new DataInputStream(ssl.getInputStream());
        out = new DataOutputStream(ssl.getOutputStream());

        byte[] keying = exportKeyingMaterial(ssl, "adb-label\u0000", null, 64);
        byte[] password = code.getBytes(StandardCharsets.UTF_8);
        byte[] combined = new byte[password.length + keying.length];
        System.arraycopy(password, 0, combined, 0, password.length);
        System.arraycopy(keying, 0, combined, password.length, keying.length);
        context = new PairingContext(true, combined);
        Log.i("LiujinAdbPairing", "pairing context created");
        if (context.message == null) {
            return false;
        }
        sendPacket(0, context.message);
        Log.i("LiujinAdbPairing", "client message sent len=" + context.message.length);
        Payload serverMessage = readPacket();
        Log.i("LiujinAdbPairing", "server message type=" + (serverMessage == null ? -1 : serverMessage.type));
        if (serverMessage == null || serverMessage.type != 0 || !context.initCipher(serverMessage.data)) {
            return false;
        }

        ByteBuffer peer = ByteBuffer.allocate(8192).order(ByteOrder.BIG_ENDIAN);
        peer.put((byte) 0);
        byte[] publicKey = key.adbPublicKeyBytes();
        peer.put(publicKey, 0, Math.min(publicKey.length, 8191));
        byte[] encryptedPeer = context.encrypt(peer.array());
        if (encryptedPeer == null) {
            return false;
        }
        sendPacket(1, encryptedPeer);
        Log.i("LiujinAdbPairing", "peer info sent len=" + encryptedPeer.length);
        Payload serverPeer = readPacket();
        if (serverPeer == null || serverPeer.type != 1) {
            return false;
        }
        byte[] decryptedPeer = context.decrypt(serverPeer.data);
        Log.i("LiujinAdbPairing", "peer reply type=" + serverPeer.type + " decrypted=" + (decryptedPeer == null ? -1 : decryptedPeer.length));
        return decryptedPeer != null && decryptedPeer.length == 8192;
    }

    private void sendPacket(int type, byte[] payload) throws IOException {
        ByteBuffer header = ByteBuffer.allocate(6).order(ByteOrder.BIG_ENDIAN);
        header.put((byte) 1);
        header.put((byte) type);
        header.putInt(payload.length);
        out.write(header.array());
        out.write(payload);
        out.flush();
    }

    private Payload readPacket() throws IOException {
        byte[] header = new byte[6];
        in.readFully(header);
        ByteBuffer buffer = ByteBuffer.wrap(header).order(ByteOrder.BIG_ENDIAN);
        int version = buffer.get() & 0xFF;
        int type = buffer.get() & 0xFF;
        int length = buffer.getInt();
        if (version != 1 || (type != 0 && type != 1) || length <= 0 || length > 16384) {
            return null;
        }
        byte[] data = new byte[length];
        in.readFully(data);
        return new Payload(type, data);
    }

    private static byte[] exportKeyingMaterial(SSLSocket socket, String label,
                                               byte[] context, int length) throws Exception {
        // Conscrypt exposes this helper on Android but it is not in the
        // public android.jar. Android's hidden-API policy filters this method
        // from reflection unless the call is exempted, so allow only the
        // Conscrypt package (the same approach used by Shizuku-based apps).
        enableConscryptHiddenApi();
        Class<?> cls = Class.forName("com.android.org.conscrypt.Conscrypt");
        Method method = cls.getMethod("exportKeyingMaterial", SSLSocket.class,
                String.class, byte[].class, int.class);
        return (byte[]) method.invoke(null, socket, label, context, length);
    }

    private static void enableConscryptHiddenApi() throws Exception {
        try {
            // Scoped exemption: only the platform Conscrypt package is opened
            // so the TLS exporter can be called on Android 12–17. The helper
            // is the Apache-2.0 org.lsposed.hiddenapibypass library.
            if (!HiddenApiBypass.addHiddenApiExemptions("Lcom/android/org/conscrypt/")) {
                throw new IllegalStateException("系统拒绝了 TLS 接口豁免");
            }
        } catch (Throwable error) {
            Log.w("LiujinAdbPairing", "hidden API exemption failed", error);
            throw new IllegalStateException("无法访问系统 TLS 会话接口", error);
        }
    }

    @Override
    public void close() {
        if (context != null) {
            try {
                context.destroy();
            } catch (Throwable ignored) {
            }
            context = null;
        }
        try {
            if (in != null) {
                in.close();
            }
        } catch (Throwable ignored) {
        }
        try {
            if (out != null) {
                out.close();
            }
        } catch (Throwable ignored) {
        }
        try {
            if (socket != null) {
                socket.close();
            }
        } catch (Throwable ignored) {
        }
    }

    private static final class Payload {
        final int type;
        final byte[] data;

        Payload(int type, byte[] data) {
            this.type = type;
            this.data = data;
        }
    }
}
