package com.liujin.remote;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.net.nsd.NsdManager;
import android.net.nsd.NsdServiceInfo;
import android.os.Build;

/**
 * Resolves Android's own wireless-debugging mDNS records. The pairing record
 * appears only after the user taps "Pair device with pairing code"; the
 * connect record appears while wireless debugging is active.
 */
final class AdbMdnsDiscovery {
    interface Listener {
        void onPort(int port);
    }

    private final Context context;
    private final String serviceType;
    private final Listener listener;
    private NsdManager manager;
    private NsdManager.DiscoveryListener discovery;
    private boolean running;
    private boolean delivered;
    private final boolean deliverOnce;

    AdbMdnsDiscovery(Context context, String serviceType, Listener listener) {
        this(context, serviceType, listener, true);
    }

    AdbMdnsDiscovery(Context context, String serviceType, Listener listener,
                     boolean deliverOnce) {
        this.context = context.getApplicationContext();
        this.serviceType = serviceType;
        this.listener = listener;
        this.deliverOnce = deliverOnce;
    }

    void start() {
        if (running) {
            return;
        }
        // Android 17 intercepts NSD browsing without the local-network
        // permission and puts its own "choose a device" picker in front of
        // the app. The ADB records are resolved silently only when the
        // permission has actually been granted.
        if (Build.VERSION.SDK_INT >= 37
                && context.checkSelfPermission(Manifest.permission.ACCESS_LOCAL_NETWORK)
                != PackageManager.PERMISSION_GRANTED) {
            return;
        }
        manager = (NsdManager) context.getSystemService(Context.NSD_SERVICE);
        if (manager == null) {
            return;
        }
        discovery = new NsdManager.DiscoveryListener() {
            @Override
            public void onDiscoveryStarted(String serviceType) {
            }

            @Override
            public void onServiceFound(NsdServiceInfo serviceInfo) {
                try {
                    manager.resolveService(serviceInfo, new NsdManager.ResolveListener() {
                        @Override
                        public void onResolveFailed(NsdServiceInfo serviceInfo, int errorCode) {
                        }

                        @Override
                        public void onServiceResolved(NsdServiceInfo resolved) {
                            if (!running || (deliverOnce && delivered)) {
                                return;
                            }
                            int port = resolved.getPort();
                            if (port > 0 && port <= 65535) {
                                if (deliverOnce) {
                                    delivered = true;
                                }
                                listener.onPort(port);
                            }
                        }
                    });
                } catch (RuntimeException ignored) {
                    // Discovery may fail if the user closes the system page;
                    // the caller can start a new discovery on retry.
                }
            }

            @Override
            public void onServiceLost(NsdServiceInfo serviceInfo) {
            }

            @Override
            public void onDiscoveryStopped(String serviceType) {
            }

            @Override
            public void onStartDiscoveryFailed(String serviceType, int errorCode) {
                running = false;
            }

            @Override
            public void onStopDiscoveryFailed(String serviceType, int errorCode) {
            }
        };
        try {
            running = true;
            // 1 = DNS-SD protocol. The public SDK constant was hidden from
            // android.jar after the legacy NsdManager API was deprecated.
            manager.discoverServices(serviceType, 1, discovery);
        } catch (RuntimeException error) {
            running = false;
        }
    }

    void stop() {
        if (!running) {
            return;
        }
        running = false;
        try {
            if (manager != null && discovery != null) {
                manager.stopServiceDiscovery(discovery);
            }
        } catch (RuntimeException ignored) {
        }
    }
}
