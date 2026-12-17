package org.voiceonly.tv;

import java.math.BigInteger;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Arrays;

import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * Pure-Java BoringSSL-compatible Ed25519 SPAKE2 + HKDF-SHA256 + AES-128-GCM for Android 11+
 * Wireless Debugging pairing (_adb-tls-pairing._tcp).
 *
 * Matches BoringSSL crypto/curve25519/spake25519.cc and AOSP pairing_auth/{pairing_auth,aes_128_gcm}.cpp
 * bit-for-bit:
 *  - Cofactor-cleared ephemeral private scalar (left_shift_3 after mod L)
 *  - BoringSSL 3-bit subgroup-clearing password scalar adjustment (pwScalar % 8 == 0)
 *  - BoringSSL fixed curve points M and N
 *  - SHA-512 transcript with 64-bit little-endian length prefixes
 *  - HKDF-SHA256 with empty salt and info "adb pairing_auth aes-128-gcm key" (32 bytes, no NUL)
 *  - AES-128-GCM with 12-byte nonce (8-byte LE sequence in bytes 0..7, zeros in 8..11)
 */
final class Spake2 {
    static final byte[] CLIENT_NAME = "adb pair client\0".getBytes(StandardCharsets.US_ASCII); // 16 bytes incl NUL
    static final byte[] SERVER_NAME = "adb pair server\0".getBytes(StandardCharsets.US_ASCII); // 16 bytes incl NUL
    private static final byte[] HKDF_INFO = "adb pairing_auth aes-128-gcm key".getBytes(StandardCharsets.US_ASCII); // 32 bytes, NO NUL

    // Ed25519 prime p = 2^255 - 19
    private static final BigInteger P = BigInteger.ONE.shiftLeft(255).subtract(BigInteger.valueOf(19));
    private static final BigInteger TWO = BigInteger.valueOf(2);
    private static final BigInteger THREE = BigInteger.valueOf(3);
    private static final BigInteger FOUR = BigInteger.valueOf(4);
    private static final BigInteger FIVE = BigInteger.valueOf(5);
    private static final BigInteger EIGHT = BigInteger.valueOf(8);
    // Curve constant d = -121665 / 121666 mod p
    private static final BigInteger D = BigInteger.valueOf(-121665)
            .multiply(BigInteger.valueOf(121666).modInverse(P)).mod(P);
    private static final BigInteger TWO_D = D.multiply(TWO).mod(P);
    // sqrt(-1) mod p = 2^((p-1)/4) mod p
    private static final BigInteger SQRT_M1 = TWO.modPow(P.subtract(BigInteger.ONE).divide(FOUR), P);
    // Prime-order subgroup order L = 2^252 + 27742317777372353535851937790883648493
    private static final BigInteger L = BigInteger.ONE.shiftLeft(252)
            .add(new BigInteger("27742317777372353535851937790883648493"));
    private static final BigInteger MOD_256 = BigInteger.ONE.shiftLeft(256);

    static final Point IDENTITY = new Point(BigInteger.ZERO, BigInteger.ONE, BigInteger.ONE, BigInteger.ZERO);
    static final Point BASE;
    static final Point M = fromAffine(
            new BigInteger("31406539342727633121250288103050113562375374900226415211311216773867585644232"),
            new BigInteger("21177308356423958466833845032658859666296341766942662650232962324899758529114"));
    static final Point N = fromAffine(
            new BigInteger("49918732221787544735331783592030787422991506689877079631459872391322455579424"),
            new BigInteger("54629554431565467720832445949441049581317094546788069926228343916274969994000"));

    static {
        BigInteger by = FOUR.multiply(FIVE.modInverse(P)).mod(P);
        BigInteger bx = recoverX(by, false);
        BASE = fromAffine(bx, by);
    }

    /** Extended twisted Edwards coordinates (X:Y:Z:T) where x=X/Z, y=Y/Z, x*y=T/Z. */
    static final class Point {
        final BigInteger X, Y, Z, T;
        Point(BigInteger X, BigInteger Y, BigInteger Z, BigInteger T) {
            this.X = X; this.Y = Y; this.Z = Z; this.T = T;
        }
    }

    private static Point fromAffine(BigInteger x, BigInteger y) {
        return new Point(x.mod(P), y.mod(P), BigInteger.ONE, x.multiply(y).mod(P));
    }

    private static Point negate(Point p) {
        return new Point(P.subtract(p.X).mod(P), p.Y, p.Z, P.subtract(p.T).mod(P));
    }

    private static Point add(Point p1, Point p2) {
        BigInteger a = p1.Y.subtract(p1.X).multiply(p2.Y.subtract(p2.X)).mod(P);
        BigInteger b = p1.Y.add(p1.X).multiply(p2.Y.add(p2.X)).mod(P);
        BigInteger c = p1.T.multiply(TWO_D).multiply(p2.T).mod(P);
        BigInteger d = p1.Z.multiply(TWO).multiply(p2.Z).mod(P);
        BigInteger e = b.subtract(a).mod(P);
        BigInteger f = d.subtract(c).mod(P);
        BigInteger g = d.add(c).mod(P);
        BigInteger h = b.add(a).mod(P);
        return new Point(
                e.multiply(f).mod(P),
                g.multiply(h).mod(P),
                f.multiply(g).mod(P),
                e.multiply(h).mod(P));
    }

    private static Point dbl(Point p) {
        BigInteger a = p.X.multiply(p.X).mod(P);
        BigInteger b = p.Y.multiply(p.Y).mod(P);
        BigInteger c = TWO.multiply(p.Z.multiply(p.Z)).mod(P);
        BigInteger h = a.add(b).mod(P);
        BigInteger xpy = p.X.add(p.Y);
        BigInteger e = h.subtract(xpy.multiply(xpy)).mod(P);
        BigInteger g = a.subtract(b).mod(P);
        BigInteger f = c.add(g).mod(P);
        return new Point(
                e.multiply(f).mod(P),
                g.multiply(h).mod(P),
                f.multiply(g).mod(P),
                e.multiply(h).mod(P));
    }

    static Point scalarMult(Point base, BigInteger k) {
        Point r = IDENTITY;
        Point q = base;
        for (int i = 0; i < k.bitLength(); i++) {
            if (k.testBit(i)) r = add(r, q);
            q = dbl(q);
        }
        return r;
    }

    static byte[] encodePoint(Point pt) {
        BigInteger zInv = pt.Z.modInverse(P);
        BigInteger x = pt.X.multiply(zInv).mod(P);
        BigInteger y = pt.Y.multiply(zInv).mod(P);
        byte[] out = toLittleEndian32(y);
        if (x.testBit(0)) out[31] |= (byte) 0x80;
        return out;
    }

    static Point decodePoint(byte[] enc) throws GeneralSecurityException {
        if (enc == null || enc.length != 32) throw new GeneralSecurityException("bad point length");
        boolean sign = (enc[31] & 0x80) != 0;
        byte[] yBytes = Arrays.copyOf(enc, 32);
        yBytes[31] &= 0x7f;
        BigInteger y = fromLittleEndian(yBytes);
        if (y.compareTo(P) >= 0) throw new GeneralSecurityException("point y >= p");
        BigInteger x = recoverX(y, sign);
        if (x == null) throw new GeneralSecurityException("point not on Ed25519 curve");
        return fromAffine(x, y);
    }

    private static BigInteger recoverX(BigInteger y, boolean sign) {
        BigInteger y2 = y.multiply(y).mod(P);
        BigInteger u = y2.subtract(BigInteger.ONE).mod(P);
        BigInteger v = D.multiply(y2).add(BigInteger.ONE).mod(P);
        BigInteger vInv = v.modInverse(P);
        BigInteger x2 = u.multiply(vInv).mod(P);
        if (x2.signum() == 0) {
            return sign ? null : BigInteger.ZERO;
        }
        BigInteger x = x2.modPow(P.add(THREE).divide(EIGHT), P);
        if (!x.multiply(x).mod(P).equals(x2)) {
            x = x.multiply(SQRT_M1).mod(P);
        }
        if (!x.multiply(x).mod(P).equals(x2)) {
            return null;
        }
        if (x.testBit(0) != sign) {
            x = P.subtract(x).mod(P);
        }
        return x;
    }

    private static BigInteger fromLittleEndian(byte[] le) {
        byte[] be = new byte[le.length + 1]; // leading 0 ensures positive
        for (int i = 0; i < le.length; i++) be[be.length - 1 - i] = le[i];
        return new BigInteger(be);
    }

    private static byte[] toLittleEndian32(BigInteger v) {
        byte[] be = v.toByteArray();
        byte[] le = new byte[32];
        int len = Math.min(32, be.length);
        for (int i = 0; i < len; i++) {
            le[i] = be[be.length - 1 - i];
        }
        return le;
    }

    // ------------------------------------------------------------------ SPAKE2 session state

    private final boolean isAlice;
    private final byte[] myName;
    private final byte[] theirName;
    private BigInteger privateKey;
    private BigInteger passwordScalar;
    private byte[] passwordHash;
    private byte[] myMsg;
    private boolean msgGenerated;
    private boolean finished;

    Spake2(boolean isAlice, byte[] myName, byte[] theirName) {
        this.isAlice = isAlice;
        this.myName = Arrays.copyOf(myName, myName.length);
        this.theirName = Arrays.copyOf(theirName, theirName.length);
    }

    static Spake2 newAdbClient() {
        return new Spake2(true, CLIENT_NAME, SERVER_NAME);
    }

    static Spake2 newAdbServer() {
        return new Spake2(false, SERVER_NAME, CLIENT_NAME);
    }

    byte[] generateMsg(byte[] password) throws GeneralSecurityException {
        if (msgGenerated) throw new IllegalStateException("SPAKE2 message already generated");
        byte[] rand64 = new byte[64];
        new SecureRandom().nextBytes(rand64);
        // x25519_sc_reduce(rand64) -> left_shift_3 (multiply by cofactor 8, mod 2^256)
        privateKey = fromLittleEndian(rand64).mod(L).shiftLeft(3).mod(MOD_256);

        MessageDigest sha512 = MessageDigest.getInstance("SHA-512");
        passwordHash = sha512.digest(password);
        BigInteger pw = fromLittleEndian(passwordHash).mod(L);
        // BoringSSL subgroup-clearing hack: add multiples of L so bottom 3 bits become 0
        BigInteger order = L;
        if (pw.testBit(0)) pw = pw.add(order);
        order = order.shiftLeft(1);
        if (pw.testBit(1)) pw = pw.add(order);
        order = order.shiftLeft(1);
        if (pw.testBit(2)) pw = pw.add(order);
        passwordScalar = pw;

        Point p = scalarMult(BASE, privateKey);
        Point mask = scalarMult(isAlice ? M : N, passwordScalar);
        myMsg = encodePoint(add(p, mask));
        msgGenerated = true;
        return Arrays.copyOf(myMsg, myMsg.length);
    }

    byte[] processMsg(byte[] theirMsg) throws GeneralSecurityException {
        if (!msgGenerated || finished) throw new IllegalStateException("invalid SPAKE2 state");
        Point qStar = decodePoint(theirMsg);
        Point peersMask = scalarMult(isAlice ? N : M, passwordScalar);
        Point q = add(qStar, negate(peersMask));
        Point dhPt = scalarMult(q, privateKey);
        if (dhPt.X.mod(P).signum() == 0) {
            throw new GeneralSecurityException("SPAKE2 produced identity point");
        }
        byte[] dhShared = encodePoint(dhPt);

        MessageDigest sha512 = MessageDigest.getInstance("SHA-512");
        if (isAlice) {
            updateLenPrefixed(sha512, myName);
            updateLenPrefixed(sha512, theirName);
            updateLenPrefixed(sha512, myMsg);
            updateLenPrefixed(sha512, theirMsg);
        } else {
            updateLenPrefixed(sha512, theirName);
            updateLenPrefixed(sha512, myName);
            updateLenPrefixed(sha512, theirMsg);
            updateLenPrefixed(sha512, myMsg);
        }
        updateLenPrefixed(sha512, dhShared);
        updateLenPrefixed(sha512, passwordHash);
        finished = true;
        return sha512.digest(); // 64 bytes
    }

    private static void updateLenPrefixed(MessageDigest md, byte[] data) {
        byte[] lenLe = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN).putLong(data.length).array();
        md.update(lenLe);
        md.update(data);
    }

    // ------------------------------------------------------------------ HKDF-SHA256 & AES-128-GCM

    static byte[] hkdfSha256(byte[] ikm, byte[] salt, byte[] info, int outLen) throws GeneralSecurityException {
        byte[] actualSalt = (salt == null || salt.length == 0) ? new byte[32] : salt;
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(actualSalt, "HmacSHA256"));
        byte[] prk = mac.doFinal(ikm);

        byte[] out = new byte[outLen];
        byte[] t = new byte[0];
        int copied = 0;
        byte counter = 1;
        while (copied < outLen) {
            mac.init(new SecretKeySpec(prk, "HmacSHA256"));
            mac.update(t);
            if (info != null) mac.update(info);
            mac.update(counter++);
            t = mac.doFinal();
            int n = Math.min(t.length, outLen - copied);
            System.arraycopy(t, 0, out, copied, n);
            copied += n;
        }
        return out;
    }

    /** AOSP pairing_auth Aes128Gcm cipher with monotonic 64-bit little-endian nonce counters. */
    static final class PairingCipher {
        private final SecretKeySpec key;
        private long encSeq;
        private long decSeq;

        PairingCipher(byte[] spakeKeyMaterial) throws GeneralSecurityException {
            byte[] aesKey = hkdfSha256(spakeKeyMaterial, null, HKDF_INFO, 16);
            this.key = new SecretKeySpec(aesKey, "AES");
        }

        byte[] encrypt(byte[] plain) throws GeneralSecurityException {
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(128, makeNonce(encSeq++)));
            return c.doFinal(plain);
        }

        byte[] decrypt(byte[] cipher) throws GeneralSecurityException {
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(128, makeNonce(decSeq++)));
            return c.doFinal(cipher);
        }

        private static byte[] makeNonce(long seq) {
            byte[] nonce = new byte[12];
            ByteBuffer.wrap(nonce).order(ByteOrder.LITTLE_ENDIAN).putLong(0, seq);
            return nonce;
        }
    }
}
