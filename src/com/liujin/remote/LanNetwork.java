package com.liujin.remote;

import android.content.Context;
import android.content.pm.PackageManager;
import android.net.ConnectivityManager;
import android.net.LinkAddress;
import android.net.LinkProperties;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.Build;

import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.util.Collections;
import java.util.Enumeration;
import java.util.Locale;

/** Finds a local-network IPv4 address and never falls back to cellular data. */
final class LanNetwork {
    static final int ERROR_NONE = 0;
    static final int ERROR_LOCAL_PERMISSION = 1;
    static final int ERROR_NO_LAN = 2;
    static final String LOCAL_NETWORK_PERMISSION =
            "android.permission.ACCESS_LOCAL_NETWORK";

    static final class State {
        final String address;
        final int error;

        State(String address, int error) {
            this.address = address;
            this.error = error;
        }
    }

    private LanNetwork() {
    }

    static State find(Context context) {
        if (Build.VERSION.SDK_INT >= 37
                && context.checkSelfPermission(LOCAL_NETWORK_PERMISSION)
                != PackageManager.PERMISSION_GRANTED) {
            return new State(null, ERROR_LOCAL_PERMISSION);
        }
        String address = activeWifiOrEthernet(context);
        if (address == null) {
            address = localWifiLikeInterface();
        }
        return address == null
                ? new State(null, ERROR_NO_LAN)
                : new State(address, ERROR_NONE);
    }

    private static String activeWifiOrEthernet(Context context) {
        try {
            ConnectivityManager manager = (ConnectivityManager)
                    context.getSystemService(Context.CONNECTIVITY_SERVICE);
            if (manager == null) {
                return null;
            }
            Network network = manager.getActiveNetwork();
            if (network == null) {
                return null;
            }
            NetworkCapabilities capabilities = manager.getNetworkCapabilities(network);
            if (capabilities == null
                    || !(capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
                    || capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET))) {
                return null;
            }
            LinkProperties properties = manager.getLinkProperties(network);
            if (properties == null) {
                return null;
            }
            for (LinkAddress link : properties.getLinkAddresses()) {
                InetAddress address = link.getAddress();
                if (address instanceof Inet4Address && usable(address)) {
                    return address.getHostAddress();
                }
            }
        } catch (RuntimeException ignored) {
            // Fall through to the interface scan below.
        }
        return null;
    }

    /**
     * Also covers a phone-hosted hotspot, where the active default network can
     * still be cellular while a local Wi-Fi interface has the LAN address.
     */
    private static String localWifiLikeInterface() {
        try {
            Enumeration<NetworkInterface> interfaces = NetworkInterface.getNetworkInterfaces();
            for (NetworkInterface networkInterface : Collections.list(interfaces)) {
                if (!networkInterface.isUp() || networkInterface.isLoopback()) {
                    continue;
                }
                String name = networkInterface.getName().toLowerCase(Locale.US);
                if (!(name.startsWith("wlan") || name.startsWith("eth")
                        || name.startsWith("swlan") || name.startsWith("softap")
                        || name.startsWith("ap") || name.startsWith("bridge"))) {
                    continue;
                }
                for (InetAddress address : Collections.list(
                        networkInterface.getInetAddresses())) {
                    if (address instanceof Inet4Address && usable(address)) {
                        return address.getHostAddress();
                    }
                }
            }
        } catch (Exception ignored) {
            // No usable local interface.
        }
        return null;
    }

    private static boolean usable(InetAddress address) {
        return address instanceof Inet4Address
                && !address.isLoopbackAddress()
                && !address.isLinkLocalAddress()
                && !address.isAnyLocalAddress();
    }
}
