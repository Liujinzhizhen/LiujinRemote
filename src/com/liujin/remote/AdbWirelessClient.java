package com.liujin.remote;

import java.io.ByteArrayOutputStream;
import java.io.Closeable;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import android.util.Log;

import javax.net.ssl.SSLSocket;

/**
 * Small ADB transport client over Android's wireless debugging TLS port.
 * It is intentionally limited to what the activation flow needs: connect
 * using our paired key and run one shell command. The key itself is paired
 * through the system pairing protocol in {@link AdbPairingClient}.
 */
final class AdbWirelessClient implements Closeable {
    private static final int VERSION = 0x01000000;
    private static final int MAX_DATA = 4096;

    private final AdbKey key;
    private Socket raw;
    private SSLSocket tls;
    private DataInputStream in;
    private DataOutputStream out;

    AdbWirelessClient(AdbKey key) {
        this.key = key;
    }

    void connect(String host, int port, int timeoutMs) throws Exception {
        Log.i("LiujinAdbPairing", "ADB connect " + host + ":" + port);
        Socket socket = new Socket();
        raw = socket;
        socket.connect(new InetSocketAddress(host, port), timeoutMs);
        socket.setTcpNoDelay(true);
        socket.setSoTimeout(timeoutMs);
        in = new DataInputStream(socket.getInputStream());
        out = new DataOutputStream(socket.getOutputStream());
        send(AdbMessage.A_CNXN, VERSION, MAX_DATA,
                "host::\u0000".getBytes(StandardCharsets.US_ASCII));
        AdbMessage reply = AdbMessage.read(in);
        if (reply.command == AdbMessage.A_STLS) {
            Log.i("LiujinAdbPairing", "ADB STLS requested");
            send(AdbMessage.A_STLS, VERSION, 0, null);
            wrapTls(host, port, timeoutMs);
            reply = AdbMessage.read(in);
        }
        if (reply.command == AdbMessage.A_AUTH) {
            Log.i("LiujinAdbPairing", "ADB AUTH requested type=" + reply.arg0);
            reply = handleAuth(reply);
        }
        if (reply.command != AdbMessage.A_CNXN) {
            throw new IOException("ADB 连接被拒绝（" + Integer.toHexString(reply.command) + "）");
        }
        Log.i("LiujinAdbPairing", "ADB CNXN ready");
    }

    private AdbMessage handleAuth(AdbMessage reply) throws Exception {
        for (int attempt = 0; attempt < 4 && reply.command == AdbMessage.A_AUTH; attempt++) {
            if (reply.arg0 == 1) {
                byte[] signature = key.signAdbToken(reply.data);
                send(AdbMessage.A_AUTH, 2, 0, signature);
            } else if (reply.arg0 == 2) {
                send(AdbMessage.A_AUTH, 2, 0, key.signAdbToken(reply.data));
            } else {
                send(AdbMessage.A_AUTH, 3, 0, key.adbPublicKeyBytes());
            }
            reply = AdbMessage.read(in);
        }
        return reply;
    }

    private void wrapTls(String host, int port, int timeoutMs) throws Exception {
        SSLSocket ssl = (SSLSocket) key.sslContext().getSocketFactory()
                .createSocket(raw, host, port, true);
        tls = ssl;
        ssl.setSoTimeout(timeoutMs);
        ssl.startHandshake();
        in = new DataInputStream(ssl.getInputStream());
        out = new DataOutputStream(ssl.getOutputStream());
    }

    private void send(int command, int arg0, int arg1, byte[] data) throws IOException {
        new AdbMessage(command, arg0, arg1, data).write(out);
    }

    /**
     * Opens an ADB shell service, returns combined stdout/stderr, and waits
     * for the shell service to close. The command uses the ordinary shell
     * command string understood by the wireless debugging daemon.
     */
    String shell(String command, int timeoutMs) throws IOException {
        Log.i("LiujinAdbPairing", "ADB shell start");
        raw.setSoTimeout(timeoutMs);
        if (tls != null) {
            tls.setSoTimeout(timeoutMs);
        }
        int localId = 1;
        byte[] payload = ("shell:" + command + "\u0000").getBytes(StandardCharsets.UTF_8);
        send(AdbMessage.A_OPEN, localId, 0, payload);
        AdbMessage reply = AdbMessage.read(in);
        if (reply.command == AdbMessage.A_CLSE) {
            send(AdbMessage.A_CLSE, localId, reply.arg0, null);
            return "";
        }
        if (reply.command != AdbMessage.A_OKAY) {
            throw new IOException("ADB shell 未打开（" + Integer.toHexString(reply.command) + "）");
        }
        int remoteId = reply.arg0;
        send(AdbMessage.A_OKAY, localId, remoteId, null);
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        while (true) {
            AdbMessage message = AdbMessage.read(in);
            if (message.command == AdbMessage.A_WRTE) {
                remoteId = message.arg0;
                if (message.data.length > 0 && output.size() < 256 * 1024) {
                    int allowed = Math.min(message.data.length, 256 * 1024 - output.size());
                    output.write(message.data, 0, allowed);
                }
                send(AdbMessage.A_OKAY, localId, remoteId, null);
            } else if (message.command == AdbMessage.A_CLSE) {
                send(AdbMessage.A_CLSE, localId, message.arg0, null);
                break;
            }
        }
        return output.toString("UTF-8");
    }

    @Override
    public void close() {
        try {
            if (tls != null) {
                tls.close();
            }
        } catch (Throwable ignored) {
        }
        try {
            if (raw != null) {
                raw.close();
            }
        } catch (Throwable ignored) {
        }
    }
}
