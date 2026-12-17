package org.voiceonly.tv;

import android.content.Context;
import android.net.nsd.NsdManager;
import android.net.nsd.NsdServiceInfo;
import android.util.Log;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Temporary local-LAN HTTP server for Phone QR Wireless Debugging Pairing (Android 11–16).
 *
 * Solves Android TV's lack of split-screen: the user scans a QR code on their phone, leaves the TV
 * on Settings -> Developer Options -> Wireless Debugging -> "Pair device with pairing code", and
 * enters the 6-digit code on their phone. This server watches _adb-tls-pairing._tcp via NsdManager,
 * runs SPAKE2 pairing right on the TV, and auto-stops on success or after 5 minutes.
 */
final class PairingServer implements java.io.Closeable {
    private static final String TAG = "VoiceOnlyPair";
    static final int DEFAULT_PORT = 47815;
    private static final long AUTO_TIMEOUT_MS = 5 * 60 * 1000L;

    interface Callback {
        void onPairingPortSeen(int port);
        void onPairingSuccess();
        void onStatusText(String msg);
    }

    private final Context app;
    private final Callback callback;
    private final String token;
    private final ServerSocket server;
    private final int listenPort;
    private final String lanIp;
    private volatile boolean running = true;
    private volatile String discoveredHost = "127.0.0.1";
    private volatile int discoveredPort;
    private NsdManager nsd;
    private NsdManager.DiscoveryListener nsdListener;
    private Thread acceptThread;
    private final ExecutorService pool = Executors.newFixedThreadPool(4);

    PairingServer(Context ctx, Callback cb) throws IOException {
        this.app = ctx.getApplicationContext();
        this.callback = cb;
        this.token = randomToken();
        ServerSocket ss;
        try {
            ss = new ServerSocket(DEFAULT_PORT);
        } catch (IOException busy) {
            ss = new ServerSocket(0);
        }
        this.server = ss;
        this.listenPort = ss.getLocalPort();
        this.lanIp = findLanIpv4();
    }

    String pairingUrl() {
        String ip = lanIp != null ? lanIp : "127.0.0.1";
        return "http://" + ip + ":" + listenPort + "/?t=" + token;
    }

    String lanIp() { return lanIp; }
    int detectedPairingPort() { return discoveredPort; }
    boolean isRunning() { return running && !server.isClosed(); }

    void start() {
        startNsdWatch();
        final long deadline = System.currentTimeMillis() + AUTO_TIMEOUT_MS;
        acceptThread = new Thread(() -> {
            try {
                server.setSoTimeout(2_000);
                while (running && System.currentTimeMillis() < deadline) {
                    try {
                        Socket client = server.accept();
                        pool.execute(() -> handle(client));
                    } catch (java.net.SocketTimeoutException ignored) {
                        // check deadline & running flag
                    } catch (IOException e) {
                        if (running) Log.w(TAG, "accept: " + e);
                        break;
                    }
                }
            } catch (Throwable t) {
                Log.w(TAG, "server loop: " + t);
            } finally {
                close();
            }
        }, "pair-http");
        acceptThread.setDaemon(true);
        acceptThread.start();
    }

    private void startNsdWatch() {
        try {
            nsd = (NsdManager) app.getSystemService(Context.NSD_SERVICE);
            if (nsd == null) return;
            final Set<String> own = AdbTlsClient.ownAddresses();
            nsdListener = new NsdManager.DiscoveryListener() {
                @Override public void onStartDiscoveryFailed(String t, int err) {}
                @Override public void onStopDiscoveryFailed(String t, int err) {}
                @Override public void onDiscoveryStarted(String t) {}
                @Override public void onDiscoveryStopped(String t) {}
                @Override public void onServiceLost(NsdServiceInfo info) {}
                @Override public void onServiceFound(NsdServiceInfo info) {
                    if (!running) return;
                    try {
                        nsd.resolveService(info, new NsdManager.ResolveListener() {
                            @Override public void onResolveFailed(NsdServiceInfo si, int err) {}
                            @Override public void onServiceResolved(NsdServiceInfo si) {
                                InetAddress a = si.getHost();
                                int p = si.getPort();
                                if (a == null || p <= 0) return;
                                String ip = a.getHostAddress();
                                if (ip != null && ip.indexOf('%') >= 0) ip = ip.substring(0, ip.indexOf('%'));
                                if (ip != null && own.contains(ip)) {
                                    discoveredHost = ip;
                                    discoveredPort = p;
                                    Log.i(TAG, "mDNS pairing port detected: " + ip + ":" + p);
                                    if (callback != null) callback.onPairingPortSeen(p);
                                }
                            }
                        });
                    } catch (Throwable ignored) { }
                }
            };
            nsd.discoverServices(AdbTlsClient.TYPE_PAIRING, NsdManager.PROTOCOL_DNS_SD, nsdListener);
        } catch (Throwable t) {
            Log.w(TAG, "nsd watch failed: " + t);
        }
    }

    /** Executes SPAKE2 pairing using the provided 6-digit code and optional port override. */
    String attemptPair(String code, int manualPort) {
        String cleanCode = code == null ? "" : code.replaceAll("[^0-9]", "");
        if (cleanCode.length() != 6) {
            return "Please enter the exact 6-digit pairing code shown on your TV.";
        }
        int port = manualPort > 0 ? manualPort : discoveredPort;
        String host = discoveredHost != null ? discoveredHost : "127.0.0.1";
        if (port <= 0) {
            AdbTlsClient.Endpoint ep = AdbTlsClient.discoverLocalService(app, AdbTlsClient.TYPE_PAIRING, 3_000);
            if (ep != null) {
                host = ep.host;
                port = ep.port;
                discoveredHost = host;
                discoveredPort = port;
            }
        }
        if (port <= 0) {
            return "Pairing dialog not detected yet. Keep TV on \"Pair device with pairing code\" (or enter the 5-digit Port shown on TV).";
        }
        // Try loopback first, then the TV's own resolved local IP
        Exception lastErr = null;
        String[] hosts = "127.0.0.1".equals(host) ? new String[]{"127.0.0.1"} : new String[]{"127.0.0.1", host};
        for (String h : hosts) {
            try {
                AdbTlsClient.pair(app.getFilesDir(), h, port, cleanCode);
                if (callback != null) callback.onPairingSuccess();
                return null; // success
            } catch (Exception e) {
                lastErr = e;
                Log.w(TAG, "pair on " + h + ":" + port + " failed: " + e);
            }
        }
        return "Pairing failed: " + (lastErr != null ? lastErr.getMessage() : "unknown error");
    }

    private void handle(Socket sock) {
        try (Socket s = sock) {
            s.setSoTimeout(5_000);
            BufferedReader r = new BufferedReader(new InputStreamReader(s.getInputStream(), StandardCharsets.UTF_8));
            String reqLine = r.readLine();
            if (reqLine == null) return;
            String[] parts = reqLine.split(" ");
            if (parts.length < 2) return;
            String method = parts[0];
            String target = parts[1];
            int contentLen = 0;
            int headerCount = 0;
            for (String line; (line = r.readLine()) != null && !line.isEmpty(); ) {
                if (++headerCount > 32 || line.length() > 4096) {
                    sendHtml(s.getOutputStream(), "431 Request Header Fields Too Large", "<h1>431</h1>");
                    return;
                }
                String lower = line.toLowerCase(Locale.US);
                if (lower.startsWith("content-length:")) {
                    try { contentLen = Integer.parseInt(line.substring(15).trim()); } catch (NumberFormatException ignored) {}
                }
            }
            String path = target;
            String query = "";
            int q = target.indexOf('?');
            if (q >= 0) { path = target.substring(0, q); query = target.substring(q + 1); }
            Map<String, String> params = parseQuery(query);
            if ("POST".equalsIgnoreCase(method) && contentLen > 0 && contentLen <= 4096) {
                char[] body = new char[contentLen];
                int off = 0;
                while (off < contentLen) {
                    int n = r.read(body, off, contentLen - off);
                    if (n < 0) break;
                    off += n;
                }
                params.putAll(parseQuery(new String(body, 0, off)));
            }
            if (!sameToken(token, params.get("t"))) {
                sendHtml(s.getOutputStream(), "403 Forbidden", "<h1>403 — Invalid Pairing Link</h1><p>Please re-scan the QR code on your TV.</p>");
                return;
            }
            if ("/pair".equals(path)) {
                if (!"POST".equalsIgnoreCase(method)) {
                    sendHtml(s.getOutputStream(), "405 Method Not Allowed", "<h1>405 — POST Required</h1>");
                    return;
                }
                String code = params.get("code");
                int port = 0;
                try {
                    String ps = params.get("port");
                    if (ps != null && !ps.trim().isEmpty()) port = Integer.parseInt(ps.trim());
                } catch (NumberFormatException ignored) {}
                if (callback != null) callback.onStatusText("Pairing with code…");
                String err = attemptPair(code, port);
                if (err == null) {
                    sendHtml(s.getOutputStream(), "200 OK", renderSuccessHtml());
                } else {
                    if (callback != null) callback.onStatusText(err);
                    sendHtml(s.getOutputStream(), "200 OK", renderFormHtml(err));
                }
                return;
            }
            sendHtml(s.getOutputStream(), "200 OK", renderFormHtml(null));
        } catch (Throwable ignored) { }
    }

    private String renderFormHtml(String error) {
        int port = discoveredPort;
        String portHint = port > 0
                ? "<div class='ok'>✓ تم اكتشاف منفذ الاقتران تلقائيًا (" + port + ") · Pairing port auto-detected (" + port + ")</div>"
                : "<div class='note'>افتح على التلفزيون: خيارات المطوّرين ← تصحيح الأخطاء اللاسلكي ← <b>إقران الجهاز برمز الإقران</b> وأبقِ النافذة مفتوحة.<br>Keep TV open on <b>Wireless Debugging → Pair device with pairing code</b>.</div>";
        String errBox = error == null ? "" : "<div class='err'>" + escHtml(error) + "</div>";
        return "<!doctype html><html><head><meta charset='utf-8'><meta name='viewport' content='width=device-width,initial-scale=1'>"
                + "<title>Voice Only — TV Pairing</title><style>"
                + "body{margin:0;padding:20px;background:#0b0c10;color:#f5f5f7;font-family:-apple-system,Segoe UI,Roboto,Arial,sans-serif;}"
                + ".card{max-width:440px;margin:0 auto;background:#1c1c1e;border:1px solid #333;border-radius:18px;padding:24px;}"
                + "h1{margin:0 0 6px;font-size:22px;} .sub{color:#98989d;font-size:14px;margin-bottom:16px;}"
                + ".ok{background:#123822;border:1px solid #34c759;color:#b8f5c8;padding:10px 12px;border-radius:10px;font-size:13px;margin-bottom:14px;}"
                + ".note{background:#182436;border:1px solid #0a84ff;color:#cfe4ff;padding:10px 12px;border-radius:10px;font-size:13px;margin-bottom:14px;line-height:1.5;}"
                + ".err{background:#3a1616;border:1px solid #ff453a;color:#ffd0cd;padding:10px 12px;border-radius:10px;font-size:13px;margin-bottom:14px;}"
                + "label{display:block;font-size:14px;font-weight:600;margin:12px 0 6px;}"
                + "input{width:100%;box-sizing:border-box;padding:14px;font-size:24px;letter-spacing:4px;text-align:center;"
                + "border-radius:12px;border:1px solid #444;background:#0f1014;color:#fff;}"
                + "input.port{font-size:18px;letter-spacing:1px;}"
                + "button{width:100%;margin-top:18px;padding:15px;font-size:17px;font-weight:700;border:0;border-radius:12px;"
                + "background:#34c759;color:#08140c;cursor:pointer;}"
                + "</style></head><body><div class='card'>"
                + "<h1>فلتر الموسيقى · Voice Only</h1>"
                + "<div class='sub'>الاقتران اللاسلكي بالتلفزيون · TV Wireless Debugging Pairing</div>"
                + portHint + errBox
                + "<form method='POST' action='/pair?t=" + token + "'>"
                + "<label>رمز الإقران (6 أرقام) · 6-Digit Pairing Code</label>"
                + "<input name='code' inputmode='numeric' pattern='[0-9]{6}' maxlength='6' placeholder='123456' required autofocus>"
                + "<label>المنفذ (اختياري) · Port (optional" + (port > 0 ? ", auto: " + port : "") + ")</label>"
                + "<input class='port' name='port' inputmode='numeric' maxlength='5' placeholder='" + (port > 0 ? String.valueOf(port) : "e.g. 37123") + "'>"
                + "<button type='submit'>إقران التلفزيون الآن · Pair TV Now</button>"
                + "</form></div></body></html>";
    }

    private static String renderSuccessHtml() {
        return "<!doctype html><html><head><meta charset='utf-8'><meta name='viewport' content='width=device-width,initial-scale=1'>"
                + "<title>Paired!</title><style>"
                + "body{margin:0;padding:24px;background:#0b0c10;color:#f5f5f7;font-family:-apple-system,Segoe UI,Roboto,Arial,sans-serif;text-align:center;}"
                + ".card{max-width:420px;margin:40px auto;background:#1c1c1e;border:1px solid #34c759;border-radius:18px;padding:28px;}"
                + "h1{color:#34c759;font-size:26px;margin:0 0 10px;} p{color:#d1d1d6;line-height:1.6;}"
                + "</style></head><body><div class='card'>"
                + "<h1>✓ تم الاقتران بنجاح! · Paired!</h1>"
                + "<p>تم ربط فلتر الموسيقى بتلفزيونك بنجاح. يمكنك إغلاق هذه الصفحة والعودة لتطبيق <b>Voice Only</b> على التلفزيون.</p>"
                + "<p>Voice Only is now paired with your TV. You can close this page and return to the app on your TV.</p>"
                + "</div></body></html>";
    }

    private static void sendHtml(OutputStream out, String status, String html) throws IOException {
        byte[] body = html.getBytes(StandardCharsets.UTF_8);
        String hdr = "HTTP/1.1 " + status + "\r\n"
                + "Content-Type: text/html; charset=utf-8\r\n"
                + "Cache-Control: no-store\r\n"
                + "Connection: close\r\n"
                + "Content-Length: " + body.length + "\r\n\r\n";
        out.write(hdr.getBytes(StandardCharsets.US_ASCII));
        out.write(body);
        out.flush();
    }

    private static Map<String, String> parseQuery(String q) {
        Map<String, String> m = new HashMap<>();
        if (q == null || q.isEmpty()) return m;
        for (String kv : q.split("&")) {
            int eq = kv.indexOf('=');
            try {
                if (eq > 0) {
                    m.put(URLDecoder.decode(kv.substring(0, eq), "UTF-8"),
                            URLDecoder.decode(kv.substring(eq + 1), "UTF-8"));
                }
            } catch (Exception ignored) {}
        }
        return m;
    }

    private static String escHtml(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\"", "&quot;").replace("'", "&#39;");
    }

    private static boolean sameToken(String expected, String actual) {
        if (expected == null || actual == null) return false;
        return MessageDigest.isEqual(expected.getBytes(StandardCharsets.US_ASCII),
                actual.getBytes(StandardCharsets.US_ASCII));
    }

    private static String randomToken() {
        byte[] b = new byte[16];
        new SecureRandom().nextBytes(b);
        StringBuilder sb = new StringBuilder(32);
        for (byte v : b) sb.append(String.format(Locale.US, "%02x", v & 0xff));
        return sb.toString();
    }

    /** Returns the TV's primary active non-loopback IPv4 LAN address (wlan0/eth0), or null if offline. */
    static String findLanIpv4() {
        String fallback = null;
        try {
            Enumeration<NetworkInterface> nics = NetworkInterface.getNetworkInterfaces();
            while (nics != null && nics.hasMoreElements()) {
                NetworkInterface nic = nics.nextElement();
                if (!nic.isUp() || nic.isLoopback() || nic.isVirtual()) continue;
                Enumeration<InetAddress> addrs = nic.getInetAddresses();
                while (addrs.hasMoreElements()) {
                    InetAddress a = addrs.nextElement();
                    if (!(a instanceof Inet4Address) || a.isLoopbackAddress() || a.isLinkLocalAddress()) continue;
                    String ip = a.getHostAddress();
                    if (a.isSiteLocalAddress()) return ip;
                    if (fallback == null) fallback = ip;
                }
            }
        } catch (Throwable ignored) { }
        return fallback;
    }

    @Override public void close() {
        running = false;
        if (nsd != null && nsdListener != null) {
            try { nsd.stopServiceDiscovery(nsdListener); } catch (Throwable ignored) { }
            nsdListener = null;
        }
        try { server.close(); } catch (Throwable ignored) { }
        pool.shutdownNow();
    }
}
