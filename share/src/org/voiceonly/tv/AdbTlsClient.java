package org.voiceonly.tv;

import android.content.Context;
import android.net.nsd.NsdManager;
import android.net.nsd.NsdServiceInfo;
import android.os.Build;
import android.util.Log;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.lang.reflect.Method;
import java.math.BigInteger;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.NetworkInterface;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyPair;
import java.security.KeyStore;
import java.security.SecureRandom;
import java.security.Signature;
import java.security.cert.Certificate;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.security.interfaces.RSAPublicKey;
import java.util.Arrays;
import java.util.Enumeration;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import javax.net.ssl.KeyManagerFactory;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLException;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.TrustManager;
import javax.net.ssl.X509TrustManager;

/**
 * Pure-Java Android 11+ Wireless Debugging TLS 1.3 + SPAKE2 pairing & NsdManager mDNS helper.
 *
 * Security invariants:
 *  - Reuses the exact same persisted 2048-bit RSA keypair as AdbClient (filesDir/adb_private.key)
 *    wrapped in a self-signed X.509v3 certificate (filesDir/adb_tls.cer).
 *  - Only ever connects to loopback (127.0.0.1 / ::1) or one of THIS TV's own local network
 *    interface addresses — never to any other device on the LAN.
 */
final class AdbTlsClient {
    private static final String TAG = "VoiceOnlyAdb";
    static final String TYPE_PAIRING = "_adb-tls-pairing._tcp.";
    static final String TYPE_CONNECT = "_adb-tls-connect._tcp.";

    private static final byte HEADER_VERSION = 1;
    private static final byte TYPE_SPAKE2_MSG = 0;
    private static final byte TYPE_PEER_INFO = 1;
    private static final int PEER_INFO_SIZE = 8192;
    private static final byte PEER_INFO_RSA_PUB_KEY = 0;
    private static final String EXPORT_LABEL = "adb-label\0"; // 10 bytes incl trailing NUL (matches AOSP)
    private static final int EXPORT_LEN = 64;

    static final class Endpoint {
        final String host;
        final int port;
        Endpoint(String host, int port) { this.host = host; this.port = port; }
    }

    // ------------------------------------------------------------------ Self-signed X.509v3 cert (pure Java DER)

    static synchronized X509Certificate loadOrMakeCert(File dir, KeyPair pair) throws IOException, GeneralSecurityException {
        File f = new File(dir, "adb_tls.cer");
        CertificateFactory cf = CertificateFactory.getInstance("X.509");
        if (f.isFile()) {
            try (FileInputStream in = new FileInputStream(f)) {
                X509Certificate existing = (X509Certificate) cf.generateCertificate(in);
                if (Arrays.equals(existing.getPublicKey().getEncoded(), pair.getPublic().getEncoded())) {
                    return existing;
                }
            } catch (Throwable ignored) { /* regenerate */ }
        }
        byte[] der = buildSelfSignedX509Der(pair);
        X509Certificate cert = (X509Certificate) cf.generateCertificate(new ByteArrayInputStream(der));
        dir.mkdirs();
        File tmp = new File(dir, "adb_tls.cer.tmp");
        try (FileOutputStream out = new FileOutputStream(tmp)) {
            out.write(der);
            out.getFD().sync();
        } catch (IOException e) {
            tmp.delete();
            throw e;
        }
        if (!tmp.renameTo(f)) {
            tmp.delete();
            throw new IOException("cannot finalize adb_tls.cer");
        }
        return cert;
    }

    /** Generates a minimal standards-compliant self-signed X.509v3 certificate in pure DER (SHA256withRSA). */
    static byte[] buildSelfSignedX509Der(KeyPair pair) throws GeneralSecurityException, IOException {
        // OID sha256WithRSAEncryption = 1.2.840.113549.1.1.11
        byte[] sigAlg = derSeq(concat(
                derOid(new byte[]{0x2a, (byte) 0x86, 0x48, (byte) 0x86, (byte) 0xf7, 0x0d, 0x01, 0x01, 0x0b}),
                new byte[]{0x05, 0x00})); // NULL
        // CN=VoiceOnly
        byte[] dn = derSeq(derSet(derSeq(concat(
                derOid(new byte[]{0x55, 0x04, 0x03}), // commonName
                derTlv(0x0c, "VoiceOnly".getBytes(StandardCharsets.UTF_8))))));
        // Validity: 2020-01-01 to 2049-12-31 (UTCTime)
        byte[] validity = derSeq(concat(
                derTlv(0x17, "200101000000Z".getBytes(StandardCharsets.US_ASCII)),
                derTlv(0x17, "491231235959Z".getBytes(StandardCharsets.US_ASCII))));
        // Positive random 64-bit serial number
        byte[] serialBytes = new byte[8];
        new SecureRandom().nextBytes(serialBytes);
        serialBytes[0] &= 0x7f;
        if (serialBytes[0] == 0) serialBytes[0] = 1;
        byte[] serial = derInt(new BigInteger(1, serialBytes));
        // v3 explicit tag [0] { INTEGER 2 }
        byte[] version = derTlv(0xa0, derInt(BigInteger.valueOf(2)));
        // SubjectPublicKeyInfo is already DER-encoded in Java's X.509 public key encoding
        byte[] spki = pair.getPublic().getEncoded();

        byte[] tbs = derSeq(concat(version, serial, sigAlg, dn, validity, dn, spki));
        Signature signer = Signature.getInstance("SHA256withRSA");
        signer.initSign(pair.getPrivate());
        signer.update(tbs);
        byte[] sig = signer.sign();

        // BIT STRING: 0 unused bits prefix + signature bytes
        byte[] sigBits = new byte[1 + sig.length];
        sigBits[0] = 0;
        System.arraycopy(sig, 0, sigBits, 1, sig.length);
        return derSeq(concat(tbs, sigAlg, derTlv(0x03, sigBits)));
    }

    private static byte[] derSeq(byte[] body) { return derTlv(0x30, body); }
    private static byte[] derSet(byte[] body) { return derTlv(0x31, body); }
    private static byte[] derOid(byte[] oidBytes) { return derTlv(0x06, oidBytes); }
    private static byte[] derInt(BigInteger v) { return derTlv(0x02, v.toByteArray()); }

    private static byte[] derTlv(int tag, byte[] content) {
        ByteArrayOutputStream o = new ByteArrayOutputStream(content.length + 6);
        o.write(tag);
        int len = content.length;
        if (len < 0x80) {
            o.write(len);
        } else if (len <= 0xff) {
            o.write(0x81); o.write(len);
        } else if (len <= 0xffff) {
            o.write(0x82); o.write((len >> 8) & 0xff); o.write(len & 0xff);
        } else {
            o.write(0x83); o.write((len >> 16) & 0xff); o.write((len >> 8) & 0xff); o.write(len & 0xff);
        }
        o.write(content, 0, content.length);
        return o.toByteArray();
    }

    private static byte[] concat(byte[]... parts) {
        int total = 0;
        for (byte[] p : parts) total += p.length;
        byte[] out = new byte[total];
        int at = 0;
        for (byte[] p : parts) { System.arraycopy(p, 0, out, at, p.length); at += p.length; }
        return out;
    }

    // ------------------------------------------------------------------ TLS 1.3 SSLContext

    static SSLContext createSslContext(File dir) throws IOException, GeneralSecurityException {
        final KeyPair pair = AdbClient.loadOrMake(dir);
        final X509Certificate cert = loadOrMakeCert(dir, pair);

        // Explicit X509ExtendedKeyManager (both Socket & Conscrypt SSLEngine) so TLS 1.3 always presents
        // our self-signed RSA client cert when adbd sends CertificateRequest (default KeyManagerFactory
        // returns null for unmatched issuers -> TLSV1_ALERT_CERTIFICATE_REQUIRED).
        javax.net.ssl.KeyManager[] km = new javax.net.ssl.KeyManager[]{new javax.net.ssl.X509ExtendedKeyManager() {
            @Override public String chooseClientAlias(String[] keyType, java.security.Principal[] issuers, Socket socket) {
                return "adb";
            }
            @Override public String chooseEngineClientAlias(String[] keyType, java.security.Principal[] issuers, javax.net.ssl.SSLEngine engine) {
                return "adb";
            }
            @Override public X509Certificate[] getCertificateChain(String alias) {
                return "adb".equals(alias) ? new X509Certificate[]{cert} : null;
            }
            @Override public java.security.PrivateKey getPrivateKey(String alias) {
                return "adb".equals(alias) ? pair.getPrivate() : null;
            }
            @Override public String[] getClientAliases(String keyType, java.security.Principal[] issuers) {
                return new String[]{"adb"};
            }
            @Override public String[] getServerAliases(String keyType, java.security.Principal[] issuers) { return null; }
            @Override public String chooseServerAlias(String keyType, java.security.Principal[] issuers, Socket socket) { return null; }
        }};

        // ADB uses TOFU / SPAKE2-authenticated self-signed peer certs on loopback/local TV only.
        TrustManager[] trustLocal = new TrustManager[]{new X509TrustManager() {
            @Override public void checkClientTrusted(X509Certificate[] c, String a) {}
            @Override public void checkServerTrusted(X509Certificate[] c, String a) {}
            @Override public X509Certificate[] getAcceptedIssuers() { return new X509Certificate[0]; }
        }};

        SSLContext ctx;
        try {
            ctx = SSLContext.getInstance("TLSv1.3");
        } catch (GeneralSecurityException e) {
            ctx = SSLContext.getInstance("TLS");
        }
        ctx.init(km, trustLocal, new SecureRandom());
        return ctx;
    }

    static SSLSocket upgradeToTls13(Socket plain, File dir, String host, int port) throws IOException, GeneralSecurityException {
        SSLSocket ssl = null;
        try {
            SSLContext ctx = createSslContext(dir);
            ssl = (SSLSocket) ctx.getSocketFactory().createSocket(plain, host, port, true);
            ssl.setUseClientMode(true);
            try {
                ssl.setEnabledProtocols(new String[]{"TLSv1.3"});
            } catch (IllegalArgumentException ignored) { /* keep provider default if TLSv1.3 label differs */ }
            ssl.startHandshake();
            return ssl;
        } catch (Throwable t) {
            if (ssl != null) try { ssl.close(); } catch (Throwable ignored) { }
            else try { plain.close(); } catch (Throwable ignored) { }
            throw t;
        }
    }

    private static byte[] exportKeyingMaterial(SSLSocket ssl) throws IOException {
        try {
            if (Build.VERSION.SDK_INT >= 31) {
                byte[] out = android.net.ssl.SSLSockets.exportKeyingMaterial(ssl, EXPORT_LABEL, null, EXPORT_LEN);
                if (out != null && out.length == EXPORT_LEN) return out;
            }
        } catch (Throwable ignored) { /* fallback for API 30 */ }
        try {
            Class<?> c = Class.forName("com.android.org.conscrypt.Conscrypt");
            Method m = c.getMethod("exportKeyingMaterial", SSLSocket.class, String.class, byte[].class, int.class);
            byte[] out = (byte[]) m.invoke(null, ssl, EXPORT_LABEL, null, EXPORT_LEN);
            if (out != null && out.length == EXPORT_LEN) return out;
        } catch (Throwable t) {
            throw new IOException("TLS exporter unavailable on this Android build: " + t.getMessage(), t);
        }
        throw new IOException("TLS exportKeyingMaterial returned empty key");
    }

    // ------------------------------------------------------------------ SPAKE2 Wireless Pairing

    /**
     * Pairs this app's RSA public key with the TV's local adbd Wireless Debugging pairing port
     * using TLS 1.3 + RFC 5705 exported key material + Ed25519 SPAKE2 + AES-128-GCM PeerInfo exchange.
     */
    static void pair(File dir, String host, int port, String pairingCode) throws IOException, GeneralSecurityException {
        if (!isLocalAddress(host)) throw new IOException("refusing non-local pairing target: " + host);
        String code = pairingCode == null ? "" : pairingCode.trim();
        if (code.isEmpty()) throw new IOException("empty pairing code");
        KeyPair pair = AdbClient.loadOrMake(dir);
        byte[] adbPub = AdbClient.androidPublicKey((RSAPublicKey) pair.getPublic());

        Socket raw = new Socket();
        try {
            raw.connect(new InetSocketAddress(host, port), 5_000);
            raw.setTcpNoDelay(true);
            raw.setSoTimeout(10_000);
        } catch (Throwable t) {
            try { raw.close(); } catch (Throwable ignored) { }
            throw t;
        }
        try (SSLSocket ssl = upgradeToTls13(raw, dir, host, port)) {
            byte[] exported = exportKeyingMaterial(ssl);
            byte[] codeBytes = code.getBytes(StandardCharsets.UTF_8);
            byte[] password = new byte[codeBytes.length + exported.length];
            System.arraycopy(codeBytes, 0, password, 0, codeBytes.length);
            System.arraycopy(exported, 0, password, codeBytes.length, exported.length);

            Spake2 spake = Spake2.newAdbClient();
            byte[] myMsg = spake.generateMsg(password);

            DataOutputStream out = new DataOutputStream(ssl.getOutputStream());
            DataInputStream in = new DataInputStream(ssl.getInputStream());

            // 1. Exchange SPAKE2 public messages
            writePacket(out, TYPE_SPAKE2_MSG, myMsg);
            byte[] theirMsg = readPacket(in, TYPE_SPAKE2_MSG, 1024);

            // 2. Derive SPAKE2 shared key -> HKDF-SHA256 -> AES-128-GCM cipher
            byte[] keyMaterial = spake.processMsg(theirMsg);
            Spake2.PairingCipher cipher = new Spake2.PairingCipher(keyMaterial);

            // 3. Build & encrypt 8192-byte PeerInfo (type=0 ADB_RSA_PUB_KEY + mincrypt key)
            byte[] ourInfo = new byte[PEER_INFO_SIZE];
            ourInfo[0] = PEER_INFO_RSA_PUB_KEY;
            int copyLen = Math.min(adbPub.length, PEER_INFO_SIZE - 1);
            System.arraycopy(adbPub, 0, ourInfo, 1, copyLen);
            byte[] encOurInfo = cipher.encrypt(ourInfo);

            writePacket(out, TYPE_PEER_INFO, encOurInfo);
            byte[] encTheirInfo = readPacket(in, TYPE_PEER_INFO, PEER_INFO_SIZE * 2);

            byte[] theirInfo;
            try {
                theirInfo = cipher.decrypt(encTheirInfo);
            } catch (GeneralSecurityException e) {
                throw new IOException("wrong pairing code or authentication rejected", e);
            }
            if (theirInfo.length != PEER_INFO_SIZE) {
                throw new IOException("unexpected PeerInfo size: " + theirInfo.length);
            }
            Log.i(TAG, "Wireless Debugging SPAKE2 pairing succeeded on " + host + ":" + port);
        } catch (SSLException e) {
            throw new IOException("TLS 1.3 handshake failed: " + e.getMessage(), e);
        }
    }

    private static void writePacket(DataOutputStream out, byte type, byte[] payload) throws IOException {
        out.writeByte(HEADER_VERSION);
        out.writeByte(type);
        out.writeInt(payload.length); // big-endian uint32 (htonl)
        out.write(payload);
        out.flush();
    }

    private static byte[] readPacket(DataInputStream in, byte expectedType, int maxLen) throws IOException {
        byte ver = in.readByte();
        byte type = in.readByte();
        int len = in.readInt(); // big-endian uint32 (ntohl)
        if (ver != HEADER_VERSION) throw new IOException("unsupported pairing header version " + ver);
        if (type != expectedType) throw new IOException("unexpected pairing packet type " + type);
        if (len <= 0 || len > maxLen) throw new IOException("invalid pairing payload length " + len);
        byte[] data = new byte[len];
        in.readFully(data);
        return data;
    }

    // ------------------------------------------------------------------ Local-only address & NsdManager discovery

    static String stripScope(String ip) {
        if (ip == null) return null;
        int pct = ip.indexOf('%');
        return pct >= 0 ? ip.substring(0, pct) : ip;
    }

    /** Returns all local IP addresses assigned to this TV (loopback + active wlan/eth interfaces, scope stripped). */
    static Set<String> ownAddresses() {
        Set<String> own = new HashSet<>();
        own.add("127.0.0.1");
        own.add("::1");
        try {
            Enumeration<NetworkInterface> nics = NetworkInterface.getNetworkInterfaces();
            while (nics != null && nics.hasMoreElements()) {
                NetworkInterface nic = nics.nextElement();
                Enumeration<InetAddress> addrs = nic.getInetAddresses();
                while (addrs.hasMoreElements()) {
                    String ip = stripScope(addrs.nextElement().getHostAddress());
                    if (ip != null) own.add(ip);
                }
            }
        } catch (Throwable ignored) { }
        return own;
    }

    /** True strictly for loopback or one of THIS TV's own network interface addresses. */
    static boolean isLocalAddress(String host) {
        if (host == null || host.isEmpty()) return false;
        String stripped = stripScope(host);
        if ("127.0.0.1".equals(stripped) || "::1".equals(stripped) || "localhost".equals(stripped)) return true;
        return ownAddresses().contains(stripped);
    }

    /** Picks a local address matching {@code own} from {@code si}, preferring IPv4 and preserving IPv6 scope IDs. */
    static String pickLocalHost(NsdServiceInfo si, Set<String> own) {
        if (si == null) return null;
        if (Build.VERSION.SDK_INT >= 34) {
            String v34 = Api34Nsd.pickLocalHost(si, own);
            if (v34 != null) return v34;
        }
        InetAddress addr = si.getHost();
        if (addr == null) return null;
        String raw = addr.getHostAddress();
        return raw != null && own.contains(stripScope(raw)) ? raw : null;
    }

    /** Isolated API 34+ NsdManager helper so Android 10–13 ART never loads ServiceInfoCallback references. */
    static final class Api34Nsd {
        interface ServiceListener {
            void onUpdated(NsdServiceInfo si);
            void onLost();
        }

        static String pickLocalHost(NsdServiceInfo si, Set<String> own) {
            try {
                java.util.List<InetAddress> addrs = si.getHostAddresses();
                if (addrs != null && !addrs.isEmpty()) {
                    String firstMatch = null;
                    for (InetAddress a : addrs) {
                        if (a == null) continue;
                        String raw = a.getHostAddress();
                        if (raw != null && own.contains(stripScope(raw))) {
                            if (a instanceof java.net.Inet4Address) return raw;
                            if (firstMatch == null) firstMatch = raw;
                        }
                    }
                    return firstMatch;
                }
            } catch (Throwable ignored) { }
            return null;
        }

        static Object register(NsdManager nsd, NsdServiceInfo info,
                               java.util.concurrent.Executor exec, ServiceListener listener) {
            NsdManager.ServiceInfoCallback cb = new NsdManager.ServiceInfoCallback() {
                @Override public void onServiceInfoCallbackRegistrationFailed(int err) {}
                @Override public void onServiceUpdated(NsdServiceInfo si) {
                    try {
                        if (listener != null) listener.onUpdated(si);
                    } catch (Throwable t) {
                        Log.w(TAG, "NSD api34 update callback error: " + t);
                    }
                }
                @Override public void onServiceLost() {
                    try {
                        if (listener != null) listener.onLost();
                    } catch (Throwable t) {
                        Log.w(TAG, "NSD api34 lost callback error: " + t);
                    }
                }
                @Override public void onServiceInfoCallbackUnregistered() {}
            };
            nsd.registerServiceInfoCallback(info, exec, cb);
            return cb;
        }

        static void unregisterAll(NsdManager nsd, java.util.List<Object> callbacks) {
            if (nsd == null || callbacks == null) return;
            for (Object o : callbacks) {
                if (o instanceof NsdManager.ServiceInfoCallback) {
                    try { nsd.unregisterServiceInfoCallback((NsdManager.ServiceInfoCallback) o); } catch (Throwable ignored) { }
                }
            }
            callbacks.clear();
        }
    }

    /**
     * Discovers a local mDNS service advertised by THIS TV (e.g. _adb-tls-connect._tcp. or _adb-tls-pairing._tcp.).
     * Strictly ignores services advertised by other devices on the LAN.
     */
    static Endpoint discoverLocalService(Context ctx, String serviceType, long timeoutMs) {
        return discoverLocalService(ctx, serviceType, timeoutMs, null);
    }

    static Endpoint discoverLocalService(Context ctx, String serviceType, long timeoutMs, final Set<Integer> skipPorts) {
        final NsdManager nsd = (NsdManager) ctx.getSystemService(Context.NSD_SERVICE);
        if (nsd == null) return null;
        final AtomicReference<Endpoint> found = new AtomicReference<>();
        final java.util.concurrent.atomic.AtomicBoolean closed = new java.util.concurrent.atomic.AtomicBoolean(false);
        final CountDownLatch latch = new CountDownLatch(1);
        final java.util.List<Object> api34Callbacks = new java.util.ArrayList<>();
        final java.util.concurrent.ExecutorService api34Exec = Build.VERSION.SDK_INT >= 34
                ? java.util.concurrent.Executors.newSingleThreadExecutor() : null;
        final java.util.ArrayDeque<NsdServiceInfo> resolveQueue = new java.util.ArrayDeque<>();
        final boolean[] resolving = {false};

        final Runnable[] drainRef = new Runnable[1];
        drainRef[0] = () -> {
            NsdServiceInfo next;
            synchronized (resolveQueue) {
                if (closed.get() || resolving[0] || found.get() != null) return;
                next = resolveQueue.poll();
                if (next == null) return;
                resolving[0] = true;
            }
            try {
                nsd.resolveService(next, new NsdManager.ResolveListener() {
                    @Override public void onResolveFailed(NsdServiceInfo si, int err) {
                        synchronized (resolveQueue) { resolving[0] = false; }
                        drainRef[0].run();
                    }

                    @Override public void onServiceResolved(NsdServiceInfo si) {
                        try {
                            if (closed.get() || si == null) return;
                            int port = si.getPort();
                            if (port > 0 && (skipPorts == null || !skipPorts.contains(port))) {
                                String ip = pickLocalHost(si, ownAddresses());
                                if (ip != null && found.compareAndSet(null, new Endpoint(ip, port))) {
                                    latch.countDown();
                                }
                            }
                        } catch (Throwable t) {
                            Log.w(TAG, "NSD resolve callback error: " + t);
                        } finally {
                            synchronized (resolveQueue) { resolving[0] = false; }
                            drainRef[0].run();
                        }
                    }
                });
            } catch (Throwable ignored) {
                synchronized (resolveQueue) { resolving[0] = false; }
                drainRef[0].run();
            }
        };

        NsdManager.DiscoveryListener listener = new NsdManager.DiscoveryListener() {
            @Override public void onStartDiscoveryFailed(String t, int err) { latch.countDown(); }
            @Override public void onStopDiscoveryFailed(String t, int err) {}
            @Override public void onDiscoveryStarted(String t) {}
            @Override public void onDiscoveryStopped(String t) {}
            @Override public void onServiceLost(NsdServiceInfo info) {}

            @Override public void onServiceFound(NsdServiceInfo info) {
                if (closed.get() || found.get() != null || info == null) return;
                if (Build.VERSION.SDK_INT >= 34 && api34Exec != null) {
                    try {
                        synchronized (api34Callbacks) {
                            if (closed.get()) return;
                            Object cb = Api34Nsd.register(nsd, info, api34Exec, new Api34Nsd.ServiceListener() {
                                @Override public void onUpdated(NsdServiceInfo si) {
                                    if (closed.get() || si == null) return;
                                    int port = si.getPort();
                                    if (port <= 0) return;
                                    if (skipPorts != null && skipPorts.contains(port)) return;
                                    String ip = pickLocalHost(si, ownAddresses());
                                    if (ip != null && found.compareAndSet(null, new Endpoint(ip, port))) {
                                        latch.countDown();
                                    }
                                }
                                @Override public void onLost() {}
                            });
                            api34Callbacks.add(cb);
                        }
                    } catch (Throwable ignored) { }
                    return;
                }
                synchronized (resolveQueue) {
                    if (closed.get()) return;
                    resolveQueue.add(info);
                }
                drainRef[0].run();
            }
        };

        try {
            nsd.discoverServices(serviceType, NsdManager.PROTOCOL_DNS_SD, listener);
            latch.await(timeoutMs, TimeUnit.MILLISECONDS);
        } catch (Throwable t) {
            Log.w(TAG, "NSD discover " + serviceType + ": " + t);
        } finally {
            closed.set(true);
            synchronized (resolveQueue) { resolveQueue.clear(); }
            try { nsd.stopServiceDiscovery(listener); } catch (Throwable ignored) { }
            if (Build.VERSION.SDK_INT >= 34) {
                synchronized (api34Callbacks) {
                    Api34Nsd.unregisterAll(nsd, api34Callbacks);
                }
            }
            if (api34Exec != null) api34Exec.shutdownNow();
        }
        return found.get();
    }

    private AdbTlsClient() {}
}
