package com.connect_screen.mirror;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.NetworkRequest;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.util.Log;

import java.net.InetAddress;
import java.net.NetworkInterface;
import java.net.SocketException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Hotspot detection manager (detection-only mode, no hotspot creation).
 * Uses dual-path detection:
 *   1. ConnectivityManager.getAllNetworks() + NetworkCallback
 *   2. NetworkInterface.getNetworkInterfaces()
 */
public class HotspotManager {

    private static final String TAG = "HotspotManager";
    private static final String PERM_DEBUG_TAG = "PERM_DEBUG";

    // 9 hotspot IP prefix patterns
    private static final Pattern[] HOTSPOT_IP_PATTERNS = {
        Pattern.compile("^192\\.168\\.43\\."),    // Android default hotspot
        Pattern.compile("^192\\.168\\.137\\."),   // Windows hotspot
        Pattern.compile("^172\\.20\\.10\\."),     // iOS hotspot
        Pattern.compile("^192\\.168\\.42\\."),    // Common hotspot
        Pattern.compile("^192\\.168\\.128\\."),   // Alternative hotspot
        Pattern.compile("^192\\.168\\.44\\."),    // Alternative hotspot
        Pattern.compile("^192\\.168\\.49\\."),    // Alternative hotspot
        Pattern.compile("^192\\.168\\.225\\."),   // Alternative hotspot
        Pattern.compile("^10\\.42\\.0\\.")        // USB tethering / hotspot
    };

    // Interface name patterns
    private static final Pattern[] HOTSPOT_INTERFACE_PATTERNS = {
        Pattern.compile(".*wlan.*", Pattern.CASE_INSENSITIVE),
        Pattern.compile(".*ap.*", Pattern.CASE_INSENSITIVE),
        Pattern.compile(".*p2p.*", Pattern.CASE_INSENSITIVE),
        Pattern.compile(".*hotspot.*", Pattern.CASE_INSENSITIVE),
        Pattern.compile(".*rndis.*", Pattern.CASE_INSENSITIVE)
    };

    private final Context context;
    private DetectionCallback callback;
    private ConnectivityManager connectivityManager;
    private ConnectivityManager.NetworkCallback networkCallback;
    private boolean isDetecting = false;

    public interface DetectionCallback {
        void onHotspotDetected(String ipAddress, String interfaceName);
        void onHotspotLost();
        void onDetectionError(String error);
    }

    public HotspotManager(Context context) {
        this.context = context.getApplicationContext();
        this.connectivityManager = (ConnectivityManager) context.getSystemService(Context.CONNECTIVITY_SERVICE);
        Log.d(PERM_DEBUG_TAG, "CP1: HotspotManager constructed");
    }

    /**
     * Hard-coded to return true — location permission is assumed granted.
     */
    public boolean hasLocationPermission() {
        Log.d(PERM_DEBUG_TAG, "CP2: hasLocationPermission() -> hardcoded true");
        return true;
    }

    /**
     * Start hotspot detection. Uses ConnectivityManager NetworkCallback
     * and falls back to NetworkInterface scanning.
     */
    public void startDetection(DetectionCallback callback) {
        if (isDetecting) {
            Log.d(TAG, "Detection already running");
            return;
        }

        this.callback = callback;
        isDetecting = true;
        Log.d(PERM_DEBUG_TAG, "CP3: startDetection() called");

        // Path 1: ConnectivityManager NetworkCallback
        try {
            NetworkRequest request = new NetworkRequest.Builder()
                    .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
                    .build();

            networkCallback = new ConnectivityManager.NetworkCallback() {
                @Override
                public void onAvailable(Network network) {
                    super.onAvailable(network);
                    Log.d(PERM_DEBUG_TAG, "CP4: NetworkCallback.onAvailable()");
                    checkNetworkForHotspot(network);
                }

                @Override
                public void onCapabilitiesChanged(Network network, NetworkCapabilities capabilities) {
                    super.onCapabilitiesChanged(network, capabilities);
                    Log.d(PERM_DEBUG_TAG, "CP5: NetworkCallback.onCapabilitiesChanged()");
                    checkNetworkForHotspot(network);
                }

                @Override
                public void onLost(Network network) {
                    super.onLost(network);
                    Log.d(TAG, "Network lost");
                    if (callback != null) {
                        callback.onHotspotLost();
                    }
                }
            };

            connectivityManager.registerNetworkCallback(request, networkCallback);
            Log.d(TAG, "NetworkCallback registered");

            // Also scan existing networks
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                Network[] networks = connectivityManager.getAllNetworks();
                for (Network network : networks) {
                    checkNetworkForHotspot(network);
                }
            }
        } catch (Exception e) {
            Log.e(TAG, "Failed to register network callback", e);
        }

        // Path 2: NetworkInterface scan (fallback / complementary)
        scanNetworkInterfaces();
    }

    /**
     * Stop hotspot detection and clean up resources.
     */
    public void stopDetection() {
        isDetecting = false;
        Log.d(PERM_DEBUG_TAG, "CP6: stopDetection() called");

        if (networkCallback != null) {
            try {
                connectivityManager.unregisterNetworkCallback(networkCallback);
            } catch (Exception e) {
                Log.e(TAG, "Failed to unregister network callback", e);
            }
            networkCallback = null;
        }

        callback = null;
    }

    private void checkNetworkForHotspot(Network network) {
        try {
            NetworkCapabilities capabilities = connectivityManager.getNetworkCapabilities(network);
            if (capabilities == null) return;

            // Check if this is a WiFi network
            if (!capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) {
                return;
            }

            // Get the link properties to find the IP address
            android.net.LinkProperties linkProperties = connectivityManager.getLinkProperties(network);
            if (linkProperties == null) return;

            for (android.net.LinkAddress linkAddress : linkProperties.getLinkAddresses()) {
                InetAddress address = linkAddress.getAddress();
                if (address == null || address.isLoopbackAddress()) continue;

                String ip = address.getHostAddress();
                if (ip == null) continue;

                // Check against hotspot IP patterns
                for (Pattern pattern : HOTSPOT_IP_PATTERNS) {
                    if (pattern.matcher(ip).find()) {
                        String interfaceName = linkProperties.getInterfaceName();
                        Log.d(TAG, "Hotspot detected via NetworkCallback: " + ip + " on " + interfaceName);
                        Log.d(PERM_DEBUG_TAG, "CP7: Hotspot IP matched: " + ip);

                        if (callback != null) {
                            callback.onHotspotDetected(ip, interfaceName != null ? interfaceName : "unknown");
                        }
                        return;
                    }
                }
            }
        } catch (Exception e) {
            Log.e(TAG, "Error checking network for hotspot", e);
        }
    }

    private void scanNetworkInterfaces() {
        try {
            Enumeration<NetworkInterface> interfaces = NetworkInterface.getNetworkInterfaces();
            List<NetworkInterface> ifaceList = Collections.list(interfaces);

            for (NetworkInterface ni : ifaceList) {
                try {
                    if (!ni.isUp() || ni.isLoopback()) continue;

                    // Check interface name against hotspot patterns
                    String name = ni.getName();
                    boolean nameMatches = false;
                    for (Pattern pattern : HOTSPOT_INTERFACE_PATTERNS) {
                        if (pattern.matcher(name).matches()) {
                            nameMatches = true;
                            break;
                        }
                    }

                    if (!nameMatches) continue;

                    // Check IP addresses
                    Enumeration<InetAddress> addresses = ni.getInetAddresses();
                    while (addresses.hasMoreElements()) {
                        InetAddress addr = addresses.nextElement();
                        if (addr.isLoopbackAddress()) continue;

                        String ip = addr.getHostAddress();
                        if (ip == null) continue;

                        // Check against hotspot IP patterns
                        for (Pattern pattern : HOTSPOT_IP_PATTERNS) {
                            if (pattern.matcher(ip).find()) {
                                Log.d(TAG, "Hotspot detected via NetworkInterface: " + ip + " on " + name);
                                if (callback != null) {
                                    callback.onHotspotDetected(ip, name);
                                }
                                return;
                            }
                        }
                    }
                } catch (Exception e) {
                    // Skip problematic interfaces
                }
            }
        } catch (SocketException e) {
            Log.e(TAG, "Failed to scan network interfaces", e);
            if (callback != null) {
                callback.onDetectionError("Failed to scan network interfaces: " + e.getMessage());
            }
        }
    }
}
