package org.voiceonly.tv;

import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.math.BigInteger;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.PrivateKey;
import java.security.Signature;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;

/**
 * A small ADB client: this TV talks to its own debug service (127.0.0.1:5555) as a shell user, the
 * way a computer does. It runs shell commands. The first connection needs the
 * "Allow USB debugging?" question on the TV answered once (tick "always allow").
 */
final class AdbClient implements java.io.Closeable {

    private static final int A_SYNC = 0x434e5953, A_CNXN = 0x4e584e43, A_AUTH = 0x48545541,
            A_OPEN = 0x4e45504f, A_OKAY = 0x59414b4f, A_CLSE = 0x45534c43, A_WRTE = 0x45545257,
            A_STLS = 0x534c5453;
    private static final int VERSION = 0x01000001, A_STLS_VERSION = 0x01000000, MAX_DATA = 256 * 1024;
    private static final int AUTH_TOKEN = 1, AUTH_SIGNATURE = 2, AUTH_RSAPUBLICKEY = 3;
    /** ASN.1 prefix of a SHA-1 digest: what the device expects in front of the 20-byte token. */
    private static final byte[] SHA1_PREFIX = {0x30, 0x21, 0x30, 0x09, 0x06, 0x05, 0x2b, 0x0e, 0x03, 0x02, 0x1a, 0x05, 0x00, 0x04, 0x14};

    /** For trying this on a computer. */
    static boolean debug;

    private final File keyDir;
    private final String host;
    private final int port;
    private Socket socket = new Socket();
    private InputStream in;
    private OutputStream out;
    private final PrivateKey privateKey;
    private final byte[] publicBlob;
    private boolean tlsActive;
    private int nextLocal = 1;

    /** Opens the key file in {@code dir} (making a new pair the first time) and connects locally only. */
    AdbClient(File dir, String host, int port) throws IOException, GeneralSecurityException {
        this(dir, host, port, 4_000);
    }

    AdbClient(File dir, String host, int port, int connectTimeoutMs) throws IOException, GeneralSecurityException {
        if (!AdbTlsClient.isLocalAddress(host)) throw new IOException("local TV only");
        this.keyDir = dir;
        this.host = host;
        this.port = port;
        KeyPair pair = loadOrMake(dir);
        privateKey = pair.getPrivate();
        publicBlob = androidPublicKey((RSAPublicKey) pair.getPublic());
        try {
            socket.connect(new InetSocketAddress(host, port), connectTimeoutMs);
            socket.setTcpNoDelay(true);
            in = new DataInputStream(socket.getInputStream());
            out = socket.getOutputStream();
        } catch (Throwable t) {
            try { socket.close(); } catch (Throwable ignored) { }
            throw t;
        }
    }

    boolean isTls() { return tlsActive; }

    // ------------------------------------------------------------------ the handshake

    /** True once connected; waits up to {@code waitMs} for the question on the TV to be answered. */
    boolean handshake(long waitMs) throws IOException, GeneralSecurityException {
        return handshake(waitMs, true);
    }

    /**
     * Authenticates with loopback adbd. When {@code allowPrompt} is false (background/boot/screensaver),
     * tries our RSA signature only and aborts before sending AUTH_RSAPUBLICKEY if unrecognized so adbd_auth
     * can never hang waiting on an invisible prompt.
     */
    boolean handshake(long waitMs, boolean allowPrompt) throws IOException, GeneralSecurityException {
        send(A_CNXN, VERSION, MAX_DATA, "host::\0".getBytes("UTF-8"));
        boolean sentSignature = false, sentKey = false;
        long deadlineNs = System.nanoTime() + waitMs * 1_000_000L;
        socket.setSoTimeout(1_000);
        while (System.nanoTime() - deadlineNs < 0) {
            Msg m;
            try {
                m = read();
            } catch (java.net.SocketTimeoutException e) {
                continue;
            } catch (java.io.EOFException e) {
                return false;
            }
            if (debug) android.util.Log.d("VoiceOnlyAdb", "got cmd=" + Integer.toHexString(m.cmd) + " arg0=" + m.arg0 + " len=" + m.data.length);
            if (m.cmd == A_CNXN) {
                socket.setSoTimeout(20_000);
                return true;
            }
            if (m.cmd == A_STLS && !tlsActive) {
                // Android 11+ Wireless Debugging (_adb-tls-connect._tcp): echo STLS and upgrade to mutual TLS 1.3.
                send(A_STLS, A_STLS_VERSION, 0, new byte[0]);
                socket.setSoTimeout(10_000);
                javax.net.ssl.SSLSocket ssl = AdbTlsClient.upgradeToTls13(socket, keyDir, host, port);
                socket = ssl;
                in = new DataInputStream(ssl.getInputStream());
                out = ssl.getOutputStream();
                tlsActive = true;
                socket.setSoTimeout(1_000);
                continue;
            }
            if (m.cmd == A_AUTH && m.arg0 == AUTH_TOKEN) {
                if (!sentSignature) {
                    sentSignature = true;
                    send(A_AUTH, AUTH_SIGNATURE, 0, sign(m.data));
                } else if (!allowPrompt) {
                    return false; // not authorized yet; never trigger an invisible TV prompt in background
                } else if (!sentKey) {
                    sentKey = true;   // the TV doesn't know this key yet: offer it (this is what shows the question)
                    send(A_AUTH, AUTH_RSAPUBLICKEY, 0, publicBlob);
                } else {
                    return false;     // re-challenged after offering public key (prompt denied/rejected)
                }
            }
        }
        return false;
    }

    // ------------------------------------------------------------------ streams

    /** Starts {@code shell:<command>} and returns its output as a stream (until the command ends). */
    InputStream shell(String command) throws IOException {
        final int local = nextLocal++;
        send(A_OPEN, local, 0, ("shell:" + command + "\0").getBytes("UTF-8"));
        final int[] remote = {0};
        // wait for OKAY
        while (true) {
            Msg m = read();
            if (m.cmd == A_OKAY && m.arg1 == local) {
                remote[0] = m.arg0;
                break;
            }
            if (m.cmd == A_CLSE && m.arg1 == local) throw new IOException("command refused");
        }
        return new InputStream() {
            private byte[] buf = new byte[0];
            private int at;
            private boolean closed;

            @Override
            public int read() throws IOException {
                byte[] one = new byte[1];
                int n = read(one, 0, 1);
                return n < 0 ? -1 : one[0] & 0xff;
            }

            @Override
            public int read(byte[] b, int off, int len) throws IOException {
                while (at >= buf.length) {
                    if (closed) return -1;
                    Msg m = AdbClient.this.read();
                    if (m.cmd == A_WRTE && m.arg1 == local) {
                        send(A_OKAY, local, remote[0], new byte[0]);
                        buf = m.data;
                        at = 0;
                    } else if (m.cmd == A_CLSE && m.arg1 == local) {
                        closed = true;
                        return -1;
                    }
                }
                int n = Math.min(len, buf.length - at);
                System.arraycopy(buf, at, b, off, n);
                at += n;
                return n;
            }
        };
    }

    /** Runs a command and returns what it printed. */
    String run(String command) throws IOException {
        InputStream s = shell(command);
        ByteArrayOutputStream all = new ByteArrayOutputStream();
        byte[] b = new byte[4096];
        int n;
        while ((n = s.read(b)) >= 0) all.write(b, 0, n);
        return all.toString("UTF-8");
    }

    @Override
    public void close() {
        try {
            socket.close();
        } catch (IOException ignored) {
        }
    }

    // ------------------------------------------------------------------ packets

    private static final class Msg {
        int cmd, arg0, arg1;
        byte[] data;
    }

    private synchronized void send(int cmd, int arg0, int arg1, byte[] data) throws IOException {
        ByteBuffer h = ByteBuffer.allocate(24).order(ByteOrder.LITTLE_ENDIAN);
        h.putInt(cmd).putInt(arg0).putInt(arg1).putInt(data.length).putInt(0).putInt(cmd ^ 0xffffffff);
        out.write(h.array());
        if (data.length > 0) out.write(data);
        out.flush();
    }

    private Msg read() throws IOException {
        byte[] head = new byte[24];
        readFully(head);
        ByteBuffer h = ByteBuffer.wrap(head).order(ByteOrder.LITTLE_ENDIAN);
        Msg m = new Msg();
        m.cmd = h.getInt();
        m.arg0 = h.getInt();
        m.arg1 = h.getInt();
        int len = h.getInt();
        if (len < 0 || len > MAX_DATA * 2) throw new IOException("bad packet length " + len);
        m.data = new byte[len];
        if (len > 0) readFully(m.data);
        return m;
    }

    private void readFully(byte[] b) throws IOException {
        int at = 0;
        while (at < b.length) {
            int n = in.read(b, at, b.length - at);
            if (n < 0) throw new java.io.EOFException("connection closed");
            at += n;
        }
    }

    // ------------------------------------------------------------------ keys

    private byte[] sign(byte[] token) throws GeneralSecurityException {
        Signature sig = Signature.getInstance("NONEwithRSA");
        sig.initSign(privateKey);
        sig.update(SHA1_PREFIX);
        sig.update(token);
        return sig.sign();
    }

    static synchronized KeyPair loadOrMake(File dir) throws IOException, GeneralSecurityException {
        File priv = new File(dir, "adb_private.key"), pub = new File(dir, "adb_public.key");
        KeyFactory kf = KeyFactory.getInstance("RSA");
        if (priv.exists() && pub.exists()) {
            try {
                return new KeyPair(kf.generatePublic(new X509EncodedKeySpec(readAll(pub))),
                        kf.generatePrivate(new PKCS8EncodedKeySpec(readAll(priv))));
            } catch (GeneralSecurityException | IOException e) {
                // unreadable: make a new pair below
            }
        }
        KeyPairGenerator gen = KeyPairGenerator.getInstance("RSA");
        gen.initialize(2048);
        KeyPair pair = gen.generateKeyPair();
        dir.mkdirs();
        writeAtomic(priv, pair.getPrivate().getEncoded(), true);
        writeAtomic(pub, pair.getPublic().getEncoded(), false);
        return pair;
    }

    private static byte[] readAll(File f) throws IOException {
        try (FileInputStream s = new FileInputStream(f)) {
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            byte[] b = new byte[2048];
            int n;
            while ((n = s.read(b)) >= 0) o.write(b, 0, n);
            return o.toByteArray();
        }
    }

    private static void writeAtomic(File target, byte[] data, boolean ownerOnly) throws IOException {
        File tmp = new File(target.getParentFile(), target.getName() + ".tmp");
        try (FileOutputStream s = new FileOutputStream(tmp)) {
            s.write(data);
            s.getFD().sync();
        } catch (IOException e) {
            tmp.delete();
            throw e;
        }
        if (ownerOnly) {
            tmp.setReadable(false, false);
            tmp.setWritable(false, false);
            tmp.setExecutable(false, false);
            tmp.setReadable(true, true);
            tmp.setWritable(true, true);
        }
        if (!tmp.renameTo(target)) {
            tmp.delete();
            throw new IOException("cannot finalize " + target.getName());
        }
    }

    /** The key as ADB wants it: Android's own "mincrypt" layout, in base64, then a name and a NUL. */
    static byte[] androidPublicKey(RSAPublicKey key) throws IOException {
        final int words = 64;   // 2048 bits
        BigInteger n = key.getModulus();
        BigInteger r32 = BigInteger.ONE.shiftLeft(32);
        long n0inv = n.mod(r32).modInverse(r32).negate().mod(r32).longValue();
        BigInteger rr = BigInteger.ONE.shiftLeft(2048).pow(2).mod(n);
        ByteBuffer b = ByteBuffer.allocate(4 + 4 + words * 4 * 2 + 4).order(ByteOrder.LITTLE_ENDIAN);
        b.putInt(words);
        b.putInt((int) n0inv);
        putWords(b, n, words);
        putWords(b, rr, words);
        b.putInt(key.getPublicExponent().intValue());
        byte[] b64 = Base64.getEncoder().encode(b.array());
        byte[] name = " voiceonly@tv\0".getBytes("UTF-8");
        byte[] all = new byte[b64.length + name.length];
        System.arraycopy(b64, 0, all, 0, b64.length);
        System.arraycopy(name, 0, all, b64.length, name.length);
        return all;
    }

    private static void putWords(ByteBuffer b, BigInteger v, int words) {
        BigInteger mask = BigInteger.ONE.shiftLeft(32).subtract(BigInteger.ONE);
        for (int i = 0; i < words; i++) {
            b.putInt(v.shiftRight(32 * i).and(mask).intValue());
        }
    }
}
