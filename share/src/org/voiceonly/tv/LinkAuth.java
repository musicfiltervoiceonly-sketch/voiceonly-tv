package org.voiceonly.tv;

import android.content.Context;

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Locale;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * Proves to each side of the local link (app on 127.0.0.1, helper as shell) that the other knows the
 * same secret, so no other app on the TV can pretend to be either one. The secret is made on the TV the
 * first time, lives in the app's private files, and reaches the helper only on its command line (which
 * other apps can't read). Nothing secret ever travels over the link: each side answers a fresh random
 * challenge with an HMAC.
 *
 *   app → helper:  hi <nonceA>
 *   helper → app:  auth <hmac("helper:" + nonceA)> <nonceH>
 *   app → helper:  auth <hmac("app:" + nonceH)>
 */
final class LinkAuth {
    /** Loaded by the service before the filter starts. */
    static volatile byte[] key;
    private static final SecureRandom RNG = new SecureRandom();

    static synchronized byte[] load(Context c) throws IOException {
        File f = new File(c.getFilesDir(), "link.key");
        byte[] loaded = null;
        if (f.exists()) {
            try {
                String raw = new String(Files.readAllBytes(f.toPath()), StandardCharsets.US_ASCII).trim();
                if (raw.length() == 64 && raw.matches("[0-9a-fA-F]+")) {
                    byte[] decoded = fromHex(raw);
                    if (decoded.length == 32) loaded = decoded;
                }
            } catch (Exception ignored) { }
        }
        if (loaded == null) {
            byte[] k = new byte[32];
            RNG.nextBytes(k);
            File tmp = new File(c.getFilesDir(), "link.key.tmp");
            Files.write(tmp.toPath(), hex(k).getBytes(StandardCharsets.US_ASCII));
            if (!tmp.renameTo(f)) {
                tmp.delete();
                throw new IOException("cannot save link key");
            }
            loaded = k;
        }
        key = loaded;
        return key;
    }

    static boolean asApp(BufferedReader in, OutputStream o, byte[] k) throws IOException {
        if (k == null) return false;
        String n = nonce();
        send(o, "hi " + n);
        String l = in.readLine();
        if (l == null) return false;
        String[] f = l.split(" ");
        if (f.length != 3 || !f[0].equals("auth") || f[2].length() < 32 || !same(f[1], mac(k, "helper:" + n))) return false;
        send(o, "auth " + mac(k, "app:" + f[2]));
        return true;
    }

    static boolean asHelper(BufferedReader in, OutputStream o, byte[] k) throws IOException {
        String l = in.readLine();
        if (l == null || !l.startsWith("hi ")) return false;
        String nonce = l.substring(3).trim();
        if (nonce.length() < 32) return false;
        String mine = nonce();
        send(o, "auth " + mac(k, "helper:" + nonce) + " " + mine);
        l = in.readLine();
        return l != null && same(l, "auth " + mac(k, "app:" + mine));
    }

    private static void send(OutputStream o, String line) throws IOException {
        o.write((line + "\n").getBytes(StandardCharsets.US_ASCII));
        o.flush();
    }

    private static String nonce() {
        byte[] b = new byte[16];
        RNG.nextBytes(b);
        return hex(b);
    }

    static String mac(byte[] k, String msg) {
        try {
            Mac m = Mac.getInstance("HmacSHA256");
            m.init(new SecretKeySpec(k, "HmacSHA256"));
            return hex(m.doFinal(msg.getBytes(StandardCharsets.US_ASCII)));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static boolean same(String a, String b) {
        return MessageDigest.isEqual(a.getBytes(StandardCharsets.US_ASCII), b.getBytes(StandardCharsets.US_ASCII));
    }

    static String hex(byte[] b) {
        StringBuilder s = new StringBuilder();
        for (byte x : b) s.append(String.format(Locale.US, "%02x", x & 0xff));
        return s.toString();
    }

    static byte[] fromHex(String s) {
        byte[] b = new byte[s.length() / 2];
        for (int i = 0; i < b.length; i++) b[i] = (byte) Integer.parseInt(s.substring(2 * i, 2 * i + 2), 16);
        return b;
    }

    private LinkAuth() {
    }
}
