package org.voiceonly.tv;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.provider.Settings;
import android.util.Log;

import java.io.IOException;
import java.net.ConnectException;
import java.security.GeneralSecurityException;

/**
 * Unified local ADB connector supporting both:
 *  - Route A: classic loopback TCP debugging (127.0.0.1:5555, instant ~800 ms probe)
 *  - Route B: Android 11+ Wireless Debugging (TLS 1.3 via mDNS _adb-tls-connect._tcp on this TV only)
 * Also provides WRITE_SECURE_SETTINGS unattended boot recovery and Android 14+ Ethernet/Wi-Fi-OFF detection.
 */
final class AdbConnector {
    private static final String TAG = "VoiceOnlyAdb";
    private static final int ROUTE_A_TIMEOUT_MS = 800;

    static AdbClient open(Context app) throws IOException, GeneralSecurityException {
        return open(app, false);
    }

    private static final String PREFS = "switch";
    private static final String KEY_ROUTE_B = "route_b_paired";

    static void markRouteBPaired(Context c) {
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_ROUTE_B, true).commit();
    }

    static boolean isRouteBPaired(Context c) {
        return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_ROUTE_B, false);
    }

    /**
     * Opens a local ADB connection to THIS TV only:
     *  - If the user explicitly paired Route B Wireless Debugging (SDK >= 30), tries Route B
     *    (_adb-tls-connect._tcp + mutual TLS 1.3) first and falls back to Route A (:5555).
     *  - Otherwise tries Route A (127.0.0.1:5555, fast 800 ms) first, then Route B if refused.
     *  - When {@code bootRecovery} is true and WRITE_SECURE_SETTINGS is held, re-enables
     *    adb_wifi_enabled=1 and waits up to 45 s for Wi-Fi + mDNS discovery.
     */
    static AdbClient open(Context app, boolean bootRecovery) throws IOException, GeneralSecurityException {
        if (Build.VERSION.SDK_INT >= 30 && isRouteBPaired(app)) {
            try {
                return openRouteB(app, bootRecovery);
            } catch (IOException routeBErr) {
                Log.i(TAG, "Route B unavailable (" + routeBErr.getMessage() + "); trying Route A :5555 fallback");
                try {
                    return new AdbClient(app.getFilesDir(), "127.0.0.1", 5555, ROUTE_A_TIMEOUT_MS);
                } catch (IOException routeAErr) {
                    throw routeBErr;
                }
            }
        }
        try {
            return new AdbClient(app.getFilesDir(), "127.0.0.1", 5555, ROUTE_A_TIMEOUT_MS);
        } catch (IOException routeAErr) {
            if (Build.VERSION.SDK_INT < 30) throw routeAErr;
            Log.i(TAG, "Route A :5555 unavailable (" + routeAErr.getMessage() + "); trying Route B TLS");
        }
        return openRouteB(app, bootRecovery);
    }

    private static AdbClient openRouteB(Context app, boolean bootRecovery) throws IOException, GeneralSecurityException {
        boolean shouldEnableWifiAdb = Keeper.isOn(app) || Keeper.isLowRamGuardEnabled(app);
        long discoverBudgetMs = 6_500L;
        if (bootRecovery && shouldEnableWifiAdb && hasWriteSecureSettings(app)) {
            enableWirelessDebuggingIfPermitted(app);
            discoverBudgetMs = 45_000L;
        } else if (shouldEnableWifiAdb && hasWriteSecureSettings(app) && isWirelessAdbDisabled(app)) {
            enableWirelessDebuggingIfPermitted(app);
            discoverBudgetMs = 8_000L;
        }

        java.util.Set<Integer> deadPorts = new java.util.HashSet<>();
        java.util.Map<Integer, Integer> portFails = new java.util.HashMap<>();
        IOException last = null;
        long deadlineNs = System.nanoTime() + discoverBudgetMs * 1_000_000L;
        int skipThreshold = 2;
        while (true) {
            long remMs = (deadlineNs - System.nanoTime()) / 1_000_000L;
            if (remMs <= 0) break;
            if ((Keeper.isOn(app) || Keeper.isLowRamGuardEnabled(app))
                    && hasWriteSecureSettings(app) && isWirelessAdbDisabled(app)) {
                enableWirelessDebuggingIfPermitted(app);
            }
            AdbTlsClient.Endpoint ep = AdbTlsClient.discoverLocalService(
                    app, AdbTlsClient.TYPE_CONNECT, Math.min(remMs, 3_500L), deadPorts);
            if (ep != null) {
                String[] hosts = "127.0.0.1".equals(ep.host) ? new String[]{"127.0.0.1"} : new String[]{"127.0.0.1", ep.host};
                for (String h : hosts) {
                    try {
                        AdbClient client = new AdbClient(app.getFilesDir(), h, ep.port, 1_500);
                        Log.i(TAG, "Route B connected to " + h + ":" + ep.port);
                        return client;
                    } catch (IOException e) {
                        last = e;
                    }
                }
                int fails = (portFails.containsKey(ep.port) ? portFails.get(ep.port) : 0) + 1;
                portFails.put(ep.port, fails);
                if (fails >= skipThreshold) {
                    deadPorts.add(ep.port);
                    Log.i(TAG, "Route B skipping stale/unready port " + ep.port + " after " + fails + " failures");
                } else {
                    Log.i(TAG, "Route B port " + ep.port + " failed once; retrying");
                }
            }
            if ((deadlineNs - System.nanoTime()) / 1_000_000L <= 500L) break;
            try { Thread.sleep(bootRecovery ? 1_000L : 400L); } catch (InterruptedException ignored) { break; }
        }
        throw last != null ? last : new ConnectException("Can't reach local debug service (:5555 or Wireless Debugging)");
    }

    static boolean hasWriteSecureSettings(Context c) {
        return c.checkSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS) == PackageManager.PERMISSION_GRANTED;
    }

    private static boolean isWirelessAdbDisabled(Context c) {
        try {
            return Settings.Global.getInt(c.getContentResolver(), "adb_wifi_enabled", 0) == 0;
        } catch (Throwable t) {
            return false;
        }
    }

    /** Re-enables Android 11+ Wireless Debugging unattended after reboot when WRITE_SECURE_SETTINGS was granted. */
    static boolean enableWirelessDebuggingIfPermitted(Context c) {
        if (Build.VERSION.SDK_INT < 30 || !hasWriteSecureSettings(c)) return false;
        try {
            boolean ok = Settings.Global.putInt(c.getContentResolver(), "adb_wifi_enabled", 1);
            Log.i(TAG, "boot recovery: set adb_wifi_enabled=1 -> " + ok);
            return ok;
        } catch (Throwable t) {
            Log.w(TAG, "set adb_wifi_enabled failed: " + t);
            return false;
        }
    }

    /**
     * Detects Android TV 14+'s Ethernet-with-Wi-Fi-OFF trap: Android disables Wireless Debugging
     * when the Wi-Fi radio is switched OFF, even when the TV has an active Ethernet cable.
     */
    static boolean isEthernetWithWifiOff(Context c) {
        if (Build.VERSION.SDK_INT < 30) return false;
        if (Build.VERSION.SDK_INT < 34 && !isRouteBPaired(c)) return false;
        try {
            ConnectivityManager cm = (ConnectivityManager) c.getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm == null) return false;
            Network active = cm.getActiveNetwork();
            if (active == null) return false;
            NetworkCapabilities caps = cm.getNetworkCapabilities(active);
            if (caps == null || !caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)) return false;
            WifiManager wm = (WifiManager) c.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
            return wm != null && !wm.isWifiEnabled();
        } catch (Throwable t) {
            return false;
        }
    }

    private AdbConnector() {}
}
