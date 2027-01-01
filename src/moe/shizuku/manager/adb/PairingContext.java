package moe.shizuku.manager.adb;

/**
 * JNI surface required by the Apache-2.0 libadb.so pairing module.
 *
 * <p>The class name and field/method signatures are part of the native
 * registration contract and must not be renamed. This is our own app's
 * wrapper; it does not call into, bind, or modify an installed manager.</p>
 */
public final class PairingContext {
    private final long nativeHandle;
    public final byte[] message;

    public PairingContext(boolean isClient, byte[] password) {
        long handle = nativeConstructor(isClient, password);
        if (handle == 0L) {
            throw new IllegalStateException("无法初始化无线配对");
        }
        nativeHandle = handle;
        message = nativeMsg(handle);
    }

    private static native long nativeConstructor(boolean isClient, byte[] password);

    private native byte[] nativeMsg(long handle);

    private native byte[] nativeEncrypt(long handle, byte[] plain);

    private native byte[] nativeDecrypt(long handle, byte[] encrypted);

    private native boolean nativeInitCipher(long handle, byte[] peerMessage);

    private native void nativeDestroy(long handle);

    public byte[] encrypt(byte[] plain) {
        return nativeEncrypt(nativeHandle, plain);
    }

    public byte[] decrypt(byte[] encrypted) {
        return nativeDecrypt(nativeHandle, encrypted);
    }

    public boolean initCipher(byte[] peerMessage) {
        return nativeInitCipher(nativeHandle, peerMessage);
    }

    public void destroy() {
        nativeDestroy(nativeHandle);
    }
}
