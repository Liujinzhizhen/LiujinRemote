package com.liujin.remote;

import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.content.pm.SigningInfo;
import android.os.Build;

import java.security.MessageDigest;

/**
 * Startup integrity check. The APK must be signed by the project's release
 * certificate and must not be a debuggable build. This is a local check only:
 * it needs no permission and performs no network access.
 */
final class IntegrityGuard {
    private static final String EXPECTED_SIGNER_SHA256 =
            "a0ff52ee62e0d37f9c28f5c73d5d6b43d15e6664d8fc4670f260ee459bdfcf8e";

    private IntegrityGuard() {
    }

    static boolean verify(Context context) {
        try {
            PackageManager manager = context.getPackageManager();
            String packageName = context.getPackageName();
            PackageInfo info;
            if (Build.VERSION.SDK_INT >= 28) {
                info = manager.getPackageInfo(
                        packageName, PackageManager.GET_SIGNING_CERTIFICATES);
            } else {
                info = manager.getPackageInfo(packageName, PackageManager.GET_SIGNATURES);
            }
            if (info == null || info.applicationInfo == null) {
                return false;
            }
            if ((info.applicationInfo.flags & ApplicationInfo.FLAG_DEBUGGABLE) != 0) {
                return false;
            }

            Signature[] signatures;
            if (Build.VERSION.SDK_INT >= 28) {
                SigningInfo signingInfo = info.signingInfo;
                if (signingInfo == null) {
                    return false;
                }
                signatures = signingInfo.hasMultipleSigners()
                        ? signingInfo.getApkContentsSigners()
                        : signingInfo.getSigningCertificateHistory();
            } else {
                signatures = info.signatures;
            }
            if (signatures == null || signatures.length == 0) {
                return false;
            }
            for (Signature signature : signatures) {
                if (signature == null) {
                    continue;
                }
                String actual = sha256(signature.toByteArray());
                if (EXPECTED_SIGNER_SHA256.equalsIgnoreCase(actual)) {
                    return true;
                }
            }
        } catch (Exception ignored) {
        }
        return false;
    }

    private static String sha256(byte[] data) throws Exception {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        byte[] hash = digest.digest(data);
        StringBuilder builder = new StringBuilder(hash.length * 2);
        for (byte value : hash) {
            builder.append(Character.forDigit((value >>> 4) & 0x0f, 16));
            builder.append(Character.forDigit(value & 0x0f, 16));
        }
        return builder.toString();
    }
}
