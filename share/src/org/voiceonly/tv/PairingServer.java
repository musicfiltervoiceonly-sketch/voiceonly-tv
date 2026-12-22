package org.voiceonly.tv;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.LinkAddress;
import android.net.LinkProperties;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.nsd.NsdManager;
import android.net.nsd.NsdServiceInfo;
import android.os.Build;
import android.util.Log;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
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
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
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
    private volatile Callback callback;
    private final String token;
    private final ServerSocket server;
    private final int listenPort;
    private volatile String lanIp;
    private volatile boolean running = true;
    private volatile String discoveredHost = "127.0.0.1";
    private volatile int discoveredPort;
    private volatile String discoveredServiceName;
    private NsdManager nsd;
    private NsdManager.DiscoveryListener nsdListener;
    private final List<Object> api34Callbacks = new ArrayList<>();
    private final ExecutorService nsdExec = Build.VERSION.SDK_INT >= 34 ? Executors.newSingleThreadExecutor() : null;
    private final ArrayDeque<NsdServiceInfo> resolveQueue = new ArrayDeque<>();
    private boolean resolving;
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
        this.lanIp = findLanIpv4(this.app);
    }

    void setCallback(Callback cb) {
        this.callback = cb;
    }

    String refreshLanIp() {
        String ip = findLanIpv4(app);
        this.lanIp = ip;
        return ip;
    }

    String pairingUrl() {
        String ip = lanIp;
        if (ip == null || ip.isEmpty()) return null;
        return "http://" + ip + ":" + listenPort + "/?t=" + token;
    }

    String lanIp() { return lanIp; }
    int detectedPairingPort() { return discoveredPort; }
    boolean isRunning() { return running && !server.isClosed(); }

    void start() {
        startNsdWatch();
        final long deadlineNs = System.nanoTime() + AUTO_TIMEOUT_MS * 1_000_000L;
        acceptThread = new Thread(() -> {
            try {
                server.setSoTimeout(2_000);
                while (running && System.nanoTime() - deadlineNs < 0) {
                    try {
                        Socket client = server.accept();
                        try {
                            pool.execute(() -> handle(client));
                        } catch (java.util.concurrent.RejectedExecutionException ree) {
                            try { client.close(); } catch (Throwable ignored) { }
                            break;
                        }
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

    private boolean onResolvedPairing(NsdServiceInfo si) {
        if (!running || si == null) return false;
        int p = si.getPort();
        if (p <= 0) return false;
        String ip = AdbTlsClient.pickLocalHost(si, AdbTlsClient.ownAddresses());
        if (ip != null) {
            discoveredHost = ip;
            discoveredPort = p;
            discoveredServiceName = si.getServiceName();
            Log.i(TAG, "mDNS pairing port detected: " + ip + ":" + p);
            Callback cb = callback;
            if (cb != null) cb.onPairingPortSeen(p);
            return true;
        }
        return false;
    }

    private void drainResolveQueue() {
        NsdServiceInfo next;
        synchronized (resolveQueue) {
            if (!running || resolving) return;
            next = resolveQueue.poll();
            if (next == null) return;
            resolving = true;
        }
        try {
            nsd.resolveService(next, new NsdManager.ResolveListener() {
                @Override public void onResolveFailed(NsdServiceInfo si, int err) {
                    synchronized (resolveQueue) { resolving = false; }
                    drainResolveQueue();
                }

                @Override public void onServiceResolved(NsdServiceInfo si) {
                    try {
                        onResolvedPairing(si);
                    } catch (Throwable t) {
                        Log.w(TAG, "pairing resolve callback error: " + t);
                    } finally {
                        synchronized (resolveQueue) { resolving = false; }
                        drainResolveQueue();
                    }
                }
            });
        } catch (Throwable ignored) {
            synchronized (resolveQueue) { resolving = false; }
            drainResolveQueue();
        }
    }

    private void startNsdWatch() {
        try {
            nsd = (NsdManager) app.getSystemService(Context.NSD_SERVICE);
            if (nsd == null) return;
            nsdListener = new NsdManager.DiscoveryListener() {
                @Override public void onStartDiscoveryFailed(String t, int err) {}
                @Override public void onStopDiscoveryFailed(String t, int err) {}
                @Override public void onDiscoveryStarted(String t) {}
                @Override public void onDiscoveryStopped(String t) {}
                @Override public void onServiceLost(NsdServiceInfo info) {
                    try {
                        String ours = discoveredServiceName;
                        String lost = info != null ? info.getServiceName() : null;
                        if (ours == null || ours.equals(lost)) {
                            discoveredPort = 0;
                            discoveredServiceName = null;
                            Callback cb = callback;
                            if (cb != null) cb.onPairingPortSeen(0);
                        }
                    } catch (Throwable t) {
                        Log.w(TAG, "pairing lost callback error: " + t);
                    }
                }
                @Override public void onServiceFound(NsdServiceInfo info) {
                    if (!running || info == null) return;
                    if (Build.VERSION.SDK_INT >= 34 && nsdExec != null) {
                        try {
                            synchronized (api34Callbacks) {
                                if (!running) return;
                                final java.util.concurrent.atomic.AtomicBoolean isLocal = new java.util.concurrent.atomic.AtomicBoolean(false);
                                Object cb = AdbTlsClient.Api34Nsd.register(nsd, info, nsdExec, new AdbTlsClient.Api34Nsd.ServiceListener() {
                                    @Override public void onUpdated(NsdServiceInfo si) {
                                        if (onResolvedPairing(si)) isLocal.set(true);
                                    }
                                    @Override public void onLost() {
                                        if (!isLocal.get()) return;
                                        discoveredPort = 0;
                                        discoveredServiceName = null;
                                        Callback c = callback;
                                        if (c != null) c.onPairingPortSeen(0);
                                    }
                                });
                                api34Callbacks.add(cb);
                            }
                        } catch (Throwable ignored) { }
                        return;
                    }
                    synchronized (resolveQueue) {
                        if (!running) return;
                        resolveQueue.add(info);
                    }
                    drainResolveQueue();
                }
            };
            nsd.discoverServices(AdbTlsClient.TYPE_PAIRING, NsdManager.PROTOCOL_DNS_SD, nsdListener);
        } catch (Throwable t) {
            Log.w(TAG, "nsd watch failed: " + t);
        }
    }

    /** Executes SPAKE2 pairing using the provided 6-digit code and optional port override, notifying callback on success. */
    String attemptPair(String code, int manualPort) {
        String err = doPair(code, manualPort);
        if (err == null) {
            Callback cb = callback;
            if (cb != null) cb.onPairingSuccess();
        }
        return err;
    }

    private String doPair(String code, int manualPort) {
        String cleanCode = normalizeDigits(code).replaceAll("[^0-9]", "");
        if (cleanCode.length() != 6) {
            return "Please enter the exact 6-digit pairing code shown on your TV.";
        }
        if (manualPort < 0 || manualPort > 65535) {
            return "Invalid port number (must be 1–65535).";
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
        Exception lastErr = tryPairHosts(host, port, cleanCode);
        if (lastErr == null) return null;

        // If connection was refused on a cached mDNS port, clear and re-discover once.
        if (manualPort <= 0 && lastErr instanceof java.net.ConnectException) {
            int stalePort = port;
            discoveredPort = 0;
            java.util.Set<Integer> skip = new java.util.HashSet<>();
            skip.add(stalePort);
            AdbTlsClient.Endpoint ep = AdbTlsClient.discoverLocalService(app, AdbTlsClient.TYPE_PAIRING, 3_000, skip);
            if (ep != null && ep.port > 0) {
                discoveredHost = ep.host;
                discoveredPort = ep.port;
                lastErr = tryPairHosts(ep.host, ep.port, cleanCode);
                if (lastErr == null) return null;
            }
        }
        return "Pairing failed: " + lastErr.getMessage();
    }

    /** Tries loopback then local IP only on transport connect failures (never double-attempts SPAKE2 on wrong PIN). */
    private Exception tryPairHosts(String host, int port, String cleanCode) {
        Exception lastErr = null;
        String[] hosts = "127.0.0.1".equals(host) ? new String[]{"127.0.0.1"} : new String[]{"127.0.0.1", host};
        for (String h : hosts) {
            try {
                AdbTlsClient.pair(app.getFilesDir(), h, port, cleanCode);
                return null;
            } catch (Exception e) {
                lastErr = e;
                Log.w(TAG, "pair on " + h + ":" + port + " failed: " + e);
                if (!(e instanceof java.net.ConnectException || e instanceof java.net.NoRouteToHostException)) {
                    break; // Connected & TLS/SPAKE2 rejected (e.g. wrong PIN) — do not double-attempt
                }
            }
        }
        return lastErr;
    }

    private static String readHeaderLine(BufferedInputStream in, int maxLen) throws IOException {
        ByteArrayOutputStream buf = new ByteArrayOutputStream(128);
        int b;
        boolean gotAny = false;
        while ((b = in.read()) >= 0) {
            gotAny = true;
            if (b == '\n') break;
            if (b == '\r') continue;
            if (buf.size() >= maxLen) return null;
            buf.write(b);
        }
        if (!gotAny) return null;
        return new String(buf.toByteArray(), StandardCharsets.ISO_8859_1);
    }

    private void handle(Socket sock) {
        try (Socket s = sock) {
            s.setSoTimeout(5_000);
            BufferedInputStream in = new BufferedInputStream(s.getInputStream());
            String reqLine = readHeaderLine(in, 4096);
            if (reqLine == null) return;
            String[] parts = reqLine.split(" ");
            if (parts.length < 2) return;
            String method = parts[0];
            String target = parts[1];
            int contentLen = 0;
            int headerCount = 0;
            while (true) {
                String line = readHeaderLine(in, 4096);
                if (line == null) {
                    sendHtml(s.getOutputStream(), "431 Request Header Fields Too Large", "<h1>431</h1>");
                    return;
                }
                if (line.isEmpty()) break;
                if (++headerCount > 32) {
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
                byte[] body = new byte[contentLen];
                int off = 0;
                while (off < contentLen) {
                    int n = in.read(body, off, contentLen - off);
                    if (n < 0) break;
                    off += n;
                }
                params.putAll(parseQuery(new String(body, 0, off, StandardCharsets.UTF_8)));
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
                String psRaw = params.get("port");
                if (psRaw != null && !psRaw.trim().isEmpty()) {
                    String psNorm = normalizeDigits(psRaw).replaceAll("[^0-9]", "");
                    try {
                        port = Integer.parseInt(psNorm);
                    } catch (NumberFormatException e) {
                        port = -1;
                    }
                    if (port < 1 || port > 65535) {
                        String err = "Invalid port number (must be 1–65535).";
                        Callback cb = callback;
                        if (cb != null) cb.onStatusText(err);
                        sendHtml(s.getOutputStream(), "200 OK", renderFormHtml(err));
                        return;
                    }
                }
                Callback cb = callback;
                if (cb != null) cb.onStatusText("Pairing with code…");
                String err = doPair(code, port);
                if (err == null) {
                    // Flush HTTP 200 HTML response to phone BEFORE notifying callback (which stops the server).
                    sendHtml(s.getOutputStream(), "200 OK", renderSuccessHtml());
                    Callback doneCb = callback;
                    if (doneCb != null) doneCb.onPairingSuccess();
                } else {
                    Callback errCb = callback;
                    if (errCb != null) errCb.onStatusText(err);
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
                + "<title>Music Filter — TV Pairing</title><style>"
                + "body{margin:0;padding:20px;background:#c5b8a2;color:#191510;font-family:-apple-system,Segoe UI,Roboto,Arial,sans-serif;}"
                + ".card{max-width:440px;margin:0 auto;background:#d6cbb8;border:1px solid rgba(120,84,22,0.36);border-radius:18px;padding:24px;}"
                + "h1{margin:0 0 6px;font-size:23px;font-family:Georgia,serif;color:#191510;} .sub{color:#3f362a;font-size:13px;margin-bottom:16px;}"
                + ".ok{background:rgba(29,80,61,0.12);border:1px solid rgba(29,80,61,0.38);color:#143a2c;padding:10px 12px;border-radius:10px;font-size:13px;margin-bottom:14px;}"
                + ".note{background:rgba(140,102,32,0.12);border:1px solid rgba(140,102,32,0.36);color:#3f362a;padding:10px 12px;border-radius:10px;font-size:13px;margin-bottom:14px;line-height:1.5;}"
                + ".err{background:rgba(185,28,28,0.12);border:1px solid #b91c1c;color:#7f1d1d;padding:10px 12px;border-radius:10px;font-size:13px;margin-bottom:14px;}"
                + "label{display:block;font-size:13px;font-weight:600;color:#3f362a;margin:12px 0 6px;}"
                + "input{width:100%;box-sizing:border-box;padding:14px;font-size:24px;letter-spacing:4px;text-align:center;"
                + "border-radius:12px;border:1px solid rgba(34,26,16,0.24);background:#e4dbc9;color:#191510;}"
                + "input:focus{outline:2px solid #1d503d;border-color:#1d503d;}"
                + "input.port{font-size:18px;letter-spacing:1px;}"
                + "button{width:100%;margin-top:18px;padding:15px;font-size:16px;font-weight:700;border:0;border-radius:999px;"
                + "background:#1d503d;color:#f7f3ea;cursor:pointer;}"
                + "</style></head><body><div class='card'>"
                + "<h1>فلتر الموسيقى · Music Filter</h1>"
                + "<div class='sub'>الاقتران اللاسلكي بالتلفزيون · TV Wireless Debugging Pairing</div>"
                + portHint + errBox
                + "<form method='POST' action='/pair?t=" + token + "'>"
                + "<label>رمز الإقران (6 أرقام) · 6-Digit Pairing Code</label>"
                + "<input name='code' inputmode='numeric' maxlength='12' placeholder='123456' required autofocus>"
                + "<label>المنفذ (اختياري) · Port (optional" + (port > 0 ? ", auto: " + port : "") + ")</label>"
                + "<input class='port' name='port' inputmode='numeric' maxlength='8' placeholder='" + (port > 0 ? String.valueOf(port) : "e.g. 37123") + "'>"
                + "<button type='submit'>إقران التلفزيون الآن · Pair TV Now</button>"
                + "</form></div></body></html>";
    }

    private static String renderSuccessHtml() {
        return "<!doctype html><html><head><meta charset='utf-8'><meta name='viewport' content='width=device-width,initial-scale=1'>"
                + "<title>Paired!</title><style>"
                + "body{margin:0;padding:24px;background:#c5b8a2;color:#191510;font-family:-apple-system,Segoe UI,Roboto,Arial,sans-serif;text-align:center;}"
                + ".card{max-width:420px;margin:40px auto;background:#d6cbb8;border:1px solid #1d503d;border-radius:18px;padding:28px;}"
                + "h1{color:#1d503d;font-family:Georgia,serif;font-size:26px;margin:0 0 10px;} p{color:#3f362a;line-height:1.6;}"
                + "</style></head><body><div class='card'>"
                + "<h1>✓ تم الاقتران بنجاح! · Paired!</h1>"
                + "<p>تم ربط فلتر الموسيقى بتلفزيونك بنجاح. يمكنك إغلاق هذه الصفحة والعودة لتطبيق <b>فلتر الموسيقى</b> على التلفزيون.</p>"
                + "<p>Music Filter is now paired with your TV. You can close this page and return to the app on your TV.</p>"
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

    static String normalizeDigits(String s) {
        if (s == null) return "";
        StringBuilder sb = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c >= '\u0660' && c <= '\u0669') sb.append((char) ('0' + (c - '\u0660')));
            else if (c >= '\u06F0' && c <= '\u06F9') sb.append((char) ('0' + (c - '\u06F0')));
            else sb.append(c);
        }
        return sb.toString();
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

    private static boolean isTunnelInterface(String name) {
        if (name == null) return false;
        String n = name.toLowerCase(Locale.US);
        return n.startsWith("tun") || n.startsWith("tap") || n.startsWith("wg")
                || n.startsWith("p2p") || n.startsWith("ppp") || n.startsWith("rmnet") || n.startsWith("lo");
    }

    private static String pickIpv4FromLinkProperties(LinkProperties lp) {
        if (lp == null || isTunnelInterface(lp.getInterfaceName())) return null;
        String fallback = null;
        for (LinkAddress la : lp.getLinkAddresses()) {
            InetAddress a = la.getAddress();
            if (!(a instanceof Inet4Address) || a.isLoopbackAddress() || a.isLinkLocalAddress()) continue;
            String ip = a.getHostAddress();
            if (a.isSiteLocalAddress()) return ip;
            if (fallback == null) fallback = ip;
        }
        return fallback;
    }

    /** Returns the TV's primary active non-VPN IPv4 LAN address (wlan0/eth0), or null if offline. */
    static String findLanIpv4(Context ctx) {
        if (ctx != null) {
            try {
                ConnectivityManager cm = (ConnectivityManager) ctx.getSystemService(Context.CONNECTIVITY_SERVICE);
                if (cm != null) {
                    Network active = cm.getActiveNetwork();
                    if (active != null) {
                        NetworkCapabilities caps = cm.getNetworkCapabilities(active);
                        if (caps == null || !caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) {
                            String ip = pickIpv4FromLinkProperties(cm.getLinkProperties(active));
                            if (ip != null) return ip;
                        }
                    }
                    for (Network net : cm.getAllNetworks()) {
                        NetworkCapabilities caps = cm.getNetworkCapabilities(net);
                        if (caps != null && caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) continue;
                        String ip = pickIpv4FromLinkProperties(cm.getLinkProperties(net));
                        if (ip != null) return ip;
                    }
                }
            } catch (Throwable ignored) { }
        }
        return findLanIpv4();
    }

    /** Returns the TV's primary active non-loopback, non-VPN IPv4 LAN address, or null if offline. */
    static String findLanIpv4() {
        String fallback = null;
        try {
            Enumeration<NetworkInterface> nics = NetworkInterface.getNetworkInterfaces();
            while (nics != null && nics.hasMoreElements()) {
                NetworkInterface nic = nics.nextElement();
                if (!nic.isUp() || nic.isLoopback() || nic.isVirtual() || isTunnelInterface(nic.getName())) continue;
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
        synchronized (api34Callbacks) {
            running = false;
            if (Build.VERSION.SDK_INT >= 34 && nsd != null) {
                AdbTlsClient.Api34Nsd.unregisterAll(nsd, api34Callbacks);
            }
        }
        synchronized (resolveQueue) { resolveQueue.clear(); }
        if (nsd != null && nsdListener != null) {
            try { nsd.stopServiceDiscovery(nsdListener); } catch (Throwable ignored) { }
            nsdListener = null;
        }
        if (nsdExec != null) nsdExec.shutdownNow();
        try { server.close(); } catch (Throwable ignored) { }
        pool.shutdown();
    }
}
