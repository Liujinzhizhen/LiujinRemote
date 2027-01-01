package com.liujin.remote;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Base64;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.math.BigInteger;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.MessageDigest;
import java.security.Principal;
import java.security.PrivateKey;
import java.security.SecureRandom;
import java.security.Signature;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.RSAKeyGenParameterSpec;
import java.util.Date;

import javax.crypto.Cipher;
import javax.net.ssl.KeyManager;
import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManager;
import javax.net.ssl.X509ExtendedKeyManager;
import javax.net.ssl.X509ExtendedTrustManager;
import java.net.Socket;
import javax.net.ssl.SSLEngine;

/**
 * Per-installation ADB client key. The private key never leaves app-private
 * storage; it is generated once and reused so a successful pairing survives
 * app restarts. The certificate is a self-signed TLS client certificate, as
 * expected by Android's wireless debugging service.
 */
final class AdbKey {
    private static final String PREFS = "liujin_wireless_adb";
    private static final String KEY_PRIVATE = "adb_private_pkcs8";
    private static final String KEY_CERT = "adb_cert_der";
    private static final Object LOCK = new Object();
    private static AdbKey instance;

    final RSAPrivateKey privateKey;
    final RSAPublicKey publicKey;
    final X509Certificate certificate;
    private final byte[] adbPublicKey;
    private final SSLContext sslContext;

    private AdbKey(RSAPrivateKey privateKey, RSAPublicKey publicKey,
                   X509Certificate certificate) throws Exception {
        this.privateKey = privateKey;
        this.publicKey = publicKey;
        this.certificate = certificate;
        this.adbPublicKey = buildAdbPublicKey(publicKey);
        SSLContext context = SSLContext.getInstance("TLSv1.3");
        context.init(new KeyManager[]{new ClientKeyManager()},
                new TrustManager[]{new TrustAll()}, new SecureRandom());
        this.sslContext = context;
    }

    static AdbKey get(Context context) throws Exception {
        synchronized (LOCK) {
            if (instance != null) {
                return instance;
            }
            SharedPreferences prefs = context.getApplicationContext()
                    .getSharedPreferences(PREFS, Context.MODE_PRIVATE);
            String savedPrivate = prefs.getString(KEY_PRIVATE, null);
            String savedCert = prefs.getString(KEY_CERT, null);
            if (savedPrivate != null && savedCert != null) {
                try {
                    byte[] privateBytes = Base64.decode(savedPrivate, Base64.NO_WRAP);
                    byte[] certBytes = Base64.decode(savedCert, Base64.NO_WRAP);
                    RSAPrivateKey priv = (RSAPrivateKey) KeyFactory.getInstance("RSA")
                            .generatePrivate(new PKCS8EncodedKeySpec(privateBytes));
                    X509Certificate cert = (X509Certificate) CertificateFactory
                            .getInstance("X.509")
                            .generateCertificate(new ByteArrayInputStream(certBytes));
                    RSAPublicKey pub = (RSAPublicKey) cert.getPublicKey();
                    instance = new AdbKey(priv, pub, cert);
                    return instance;
                } catch (Throwable ignored) {
                    // Corrupt or from an incompatible install: create a fresh
                    // identity. It must then be paired again.
                }
            }
            KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(new RSAKeyGenParameterSpec(2048, RSAKeyGenParameterSpec.F4));
            KeyPair pair = generator.generateKeyPair();
            RSAPrivateKey priv = (RSAPrivateKey) pair.getPrivate();
            RSAPublicKey pub = (RSAPublicKey) pair.getPublic();
            byte[] certBytes = createSelfSignedCertificate(priv, pub);
            X509Certificate cert = (X509Certificate) CertificateFactory
                    .getInstance("X.509")
                    .generateCertificate(new ByteArrayInputStream(certBytes));
            prefs.edit()
                    .putString(KEY_PRIVATE, Base64.encodeToString(privateBytes(priv),
                            Base64.NO_WRAP))
                    .putString(KEY_CERT, Base64.encodeToString(certBytes, Base64.NO_WRAP))
                    .apply();
            instance = new AdbKey(priv, pub, cert);
            return instance;
        }
    }

    private static byte[] privateBytes(RSAPrivateKey key) {
        return key.getEncoded();
    }

    SSLContext sslContext() {
        return sslContext;
    }

    /** ADB public key in the "base64 payload + comment + NUL" wire format. */
    byte[] adbPublicKeyBytes() {
        return adbPublicKey.clone();
    }

    /** Base64 payload without the comment, used to identify our key in dumpsys adb. */
    String adbPublicKeyBase64() {
        int end = 0;
        while (end < adbPublicKey.length && adbPublicKey[end] != ' ') {
            end++;
        }
        return new String(adbPublicKey, 0, end, StandardCharsets.US_ASCII);
    }

    /** Signs an ADB AUTH token with PKCS#1 v1.5 / SHA-1 DigestInfo semantics. */
    byte[] signAdbToken(byte[] token) throws Exception {
        int length = (privateKey.getModulus().bitLength() + 7) / 8;
        byte[] digestInfo = new byte[]{
                0x30, 0x21, 0x30, 0x09, 0x06, 0x05, 0x2b, 0x0e, 0x03, 0x02, 0x1a,
                0x05, 0x00, 0x04, 0x14
        };
        byte[] block = new byte[length];
        block[0] = 0x00;
        block[1] = 0x01;
        int psLength = length - 3 - digestInfo.length - token.length;
        for (int i = 0; i < psLength; i++) {
            block[2 + i] = (byte) 0xFF;
        }
        block[2 + psLength] = 0x00;
        System.arraycopy(digestInfo, 0, block, 3 + psLength, digestInfo.length);
        System.arraycopy(token, 0, block, 3 + psLength + digestInfo.length, token.length);
        Cipher cipher = Cipher.getInstance("RSA/ECB/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, privateKey);
        return cipher.doFinal(block);
    }

    private static byte[] buildAdbPublicKey(RSAPublicKey key) {
        BigInteger modulus = key.getModulus();
        BigInteger base = BigInteger.ONE.shiftLeft(32);
        BigInteger n0inv = modulus.remainder(base).modInverse(base).negate();
        BigInteger rr = BigInteger.ONE.shiftLeft(2048).modPow(BigInteger.valueOf(2L), modulus);
        ByteBuffer buffer = ByteBuffer.allocate(4 * (2 + 64 + 64 + 1)).order(ByteOrder.LITTLE_ENDIAN);
        buffer.putInt(64);
        buffer.putInt(n0inv.intValue());
        putWords(buffer, modulus);
        putWords(buffer, rr);
        buffer.putInt(key.getPublicExponent().intValue());
        byte[] encoded = Base64.encode(buffer.array(), Base64.NO_WRAP);
        byte[] comment = " shizuku\u0000".getBytes(StandardCharsets.US_ASCII);
        byte[] result = new byte[encoded.length + comment.length];
        System.arraycopy(encoded, 0, result, 0, encoded.length);
        System.arraycopy(comment, 0, result, encoded.length, comment.length);
        return result;
    }

    private static void putWords(ByteBuffer buffer, BigInteger value) {
        BigInteger base = BigInteger.ONE.shiftLeft(32);
        BigInteger current = value;
        for (int i = 0; i < 64; i++) {
            BigInteger[] qr = current.divideAndRemainder(base);
            buffer.putInt(qr[1].intValue());
            current = qr[0];
        }
    }

    // ---------------------------------------------------------------------
    // Minimal DER encoder for a self-signed X.509 v3 certificate. Using a
    // tiny encoder avoids adding a multi-megabyte crypto dependency to APK.
    // ---------------------------------------------------------------------

    private static byte[] createSelfSignedCertificate(RSAPrivateKey privateKey,
                                                     RSAPublicKey publicKey) throws Exception {
        byte[] signatureAlgorithm = sequence(oid(1, 2, 840, 113549, 1, 1, 11), NULL);
        byte[] name = sequence(set(sequence(oid(2, 5, 4, 3), utf8("Liujin Remote ADB"))));
        byte[] validity = sequence(
                utcTime("260101000000Z"),
                utcTime("491231235959Z"));
        byte[] serialBytes = new byte[9];
        new SecureRandom().nextBytes(serialBytes);
        serialBytes[0] = 0x01; // positive
        byte[] version = tagged(0xA0, integer(BigInteger.valueOf(2)));
        byte[] tbs = sequence(
                version,
                integer(new BigInteger(serialBytes)),
                signatureAlgorithm,
                name,
                validity,
                name,
                publicKey.getEncoded());
        Signature signer = Signature.getInstance("SHA256withRSA");
        signer.initSign(privateKey);
        signer.update(tbs);
        byte[] signature = signer.sign();
        return sequence(tbs, signatureAlgorithm, tagged(0x03, concat(new byte[]{0x00}, signature)));
    }

    private static byte[] sequence(byte[]... parts) {
        return tlv(0x30, concat(parts));
    }

    private static byte[] set(byte[]... parts) {
        return tlv(0x31, concat(parts));
    }

    private static byte[] tagged(int tag, byte[] value) {
        return tlv(tag, value);
    }

    private static byte[] integer(BigInteger value) {
        return tlv(0x02, value.toByteArray());
    }

    private static byte[] utf8(String value) {
        return tlv(0x0C, value.getBytes(StandardCharsets.UTF_8));
    }

    private static byte[] utcTime(String value) {
        return tlv(0x17, value.getBytes(StandardCharsets.US_ASCII));
    }

    private static byte[] oid(int... arcs) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(arcs[0] * 40 + arcs[1]);
        for (int i = 2; i < arcs.length; i++) {
            int value = arcs[i];
            int[] tmp = new int[6];
            int count = 0;
            do {
                tmp[count++] = value & 0x7F;
                value >>>= 7;
            } while (value != 0);
            for (int j = count - 1; j >= 0; j--) {
                out.write(tmp[j] | (j > 0 ? 0x80 : 0));
            }
        }
        return tlv(0x06, out.toByteArray());
    }

    private static final byte[] NULL = new byte[]{0x05, 0x00};

    private static byte[] tlv(int tag, byte[] value) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(tag);
        int length = value.length;
        if (length < 128) {
            out.write(length);
        } else if (length < 256) {
            out.write(0x81);
            out.write(length);
        } else if (length < 65536) {
            out.write(0x82);
            out.write((length >>> 8) & 0xFF);
            out.write(length & 0xFF);
        } else {
            out.write(0x83);
            out.write((length >>> 16) & 0xFF);
            out.write((length >>> 8) & 0xFF);
            out.write(length & 0xFF);
        }
        out.write(value, 0, value.length);
        return out.toByteArray();
    }

    private static byte[] concat(byte[]... arrays) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        for (byte[] array : arrays) {
            out.write(array, 0, array.length);
        }
        return out.toByteArray();
    }

    private final class ClientKeyManager extends X509ExtendedKeyManager {
        private static final String ALIAS = "liujin-adb";

        @Override
        public String chooseClientAlias(String[] keyTypes, Principal[] issuers, Socket socket) {
            return choose(keyTypes);
        }

        @Override
        public String chooseEngineClientAlias(String[] keyTypes, Principal[] issuers,
                                              SSLEngine engine) {
            return choose(keyTypes);
        }

        private String choose(String[] keyTypes) {
            if (keyTypes == null) {
                return null;
            }
            for (String type : keyTypes) {
                if (type != null && type.toUpperCase().contains("RSA")) {
                    return ALIAS;
                }
            }
            return null;
        }

        @Override
        public String chooseServerAlias(String keyType, Principal[] issuers, Socket socket) {
            return null;
        }

        @Override
        public X509Certificate[] getCertificateChain(String alias) {
            return ALIAS.equals(alias) ? new X509Certificate[]{certificate} : null;
        }

        @Override
        public String[] getClientAliases(String keyType, Principal[] issuers) {
            return new String[]{ALIAS};
        }

        @Override
        public PrivateKey getPrivateKey(String alias) {
            return ALIAS.equals(alias) ? privateKey : null;
        }

        @Override
        public String[] getServerAliases(String keyType, Principal[] issuers) {
            return null;
        }
    }

    private static final class TrustAll extends X509ExtendedTrustManager {
        @Override
        public void checkClientTrusted(X509Certificate[] chain, String authType) {
        }

        @Override
        public void checkClientTrusted(X509Certificate[] chain, String authType,
                                       Socket socket) {
        }

        @Override
        public void checkClientTrusted(X509Certificate[] chain, String authType,
                                       SSLEngine engine) {
        }

        @Override
        public void checkServerTrusted(X509Certificate[] chain, String authType) {
        }

        @Override
        public void checkServerTrusted(X509Certificate[] chain, String authType,
                                       Socket socket) {
        }

        @Override
        public void checkServerTrusted(X509Certificate[] chain, String authType,
                                       SSLEngine engine) {
        }

        @Override
        public X509Certificate[] getAcceptedIssuers() {
            return new X509Certificate[0];
        }
    }
}
