package org.voiceonly.tv;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.util.Log;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Locale;

/**
 * User-triggered one-click SHA-256 updater.
 * ZERO background network pings: network calls happen strictly when the user clicks "Check for Updates".
 * Enforces HTTPS (or loopback 127.0.0.1 for local QA), verifies SHA-256 strictly before handing off
 * to Android's PackageInstaller (which itself enforces matching release signing keys).
 */
final class Updater {
    private static final String TAG = FilterService.TAG;
    static final String DEFAULT_MANIFEST_URL = "https://musicfilter.org/latest.json";
    private static final int TIMEOUT_MS = 10_000;
    private static final int APK_READ_TIMEOUT_MS = 30_000;
    private static final long MAX_MANIFEST_BYTES = 64 * 1024;
    private static final long MAX_APK_BYTES = 100L * 1024 * 1024;
    private static final java.util.concurrent.atomic.AtomicBoolean DOWNLOADING =
            new java.util.concurrent.atomic.AtomicBoolean(false);

    enum InstallResult { LAUNCHED, NEEDS_PERMISSION, NO_HANDLER, NO_FILE }

    static final class Release {
        final long versionCode;
        final String versionName;
        final int minSdk;
        final String apkUrl;
        final String sha256;
        final String notesEn;
        final String notesAr;

        Release(long versionCode, String versionName, int minSdk, String apkUrl, String sha256,
                String notesEn, String notesAr) {
            this.versionCode = versionCode;
            this.versionName = versionName;
            this.minSdk = minSdk;
            this.apkUrl = apkUrl;
            this.sha256 = sha256;
            this.notesEn = notesEn;
            this.notesAr = notesAr;
        }
    }

    interface CheckCallback {
        void onUpToDate(String currentName);
        void onUpdateAvailable(Release release);
        void onError(String message);
    }

    interface DownloadCallback {
        void onProgress(int percent, long downloadedBytes, long totalBytes);
        void onVerified(File apkFile);
        void onError(String message);
    }

    static long currentVersionCode(Context c) {
        try {
            PackageInfo pi = c.getPackageManager().getPackageInfo(c.getPackageName(), 0);
            return pi.getLongVersionCode();
        } catch (Throwable t) {
            return 0;
        }
    }

    static String currentVersionName(Context c) {
        try {
            PackageInfo pi = c.getPackageManager().getPackageInfo(c.getPackageName(), 0);
            return pi.versionName != null ? pi.versionName : "2.3.3";
        } catch (Throwable t) {
            return "2.3.3";
        }
    }

    static String manifestUrl(Context c) {
        String custom = c.getSharedPreferences("voiceonly", Context.MODE_PRIVATE)
                .getString("updater_url", DEFAULT_MANIFEST_URL);
        return isAllowedUrl(custom) ? custom : DEFAULT_MANIFEST_URL;
    }

    /** Only HTTPS URLs (and local 127.0.0.1 loopback for offline QA tests) are ever accepted. */
    static boolean isAllowedUrl(String url) {
        if (url == null) return false;
        String u = url.trim();
        try {
            URL parsed = new URL(u);
            if (parsed.getUserInfo() != null) return false;
            String proto = parsed.getProtocol();
            String host = parsed.getHost();
            if (host == null || host.isEmpty()) return false;
            if ("https".equalsIgnoreCase(proto)) return true;
            return "http".equalsIgnoreCase(proto) && "127.0.0.1".equals(host);
        } catch (Exception e) {
            return false;
        }
    }

    static Release parseManifest(String json) throws Exception {
        JSONObject o = new JSONObject(json);
        long vc = o.getLong("versionCode");
        String vn = o.getString("versionName").trim();
        int minSdk = o.optInt("minSdk", 29);
        String apkUrl = o.getString("apkUrl").trim();
        String sha = o.getString("sha256").trim().toLowerCase(Locale.US);
        String notesEn = o.isNull("notesEn") ? "" : o.optString("notesEn", "");
        String notesAr = o.isNull("notesAr") ? notesEn : o.optString("notesAr", notesEn);
        if (!isAllowedUrl(apkUrl)) throw new IOException("insecure APK URL rejected");
        if (!sha.matches("[0-9a-f]{64}")) throw new IOException("invalid SHA-256 in update manifest");
        return new Release(vc, vn, minSdk, apkUrl, sha, notesEn, notesAr);
    }

    /** User-triggered check for updates (never called automatically in background). */
    static void check(Context ctx, CheckCallback cb) {
        final Context app = ctx.getApplicationContext();
        final String url = manifestUrl(app);
        new Thread(() -> {
            try {
                byte[] body = httpGetBytes(url, MAX_MANIFEST_BYTES);
                Release rel = parseManifest(new String(body, StandardCharsets.UTF_8));
                long cur = currentVersionCode(app);
                if (rel.minSdk > Build.VERSION.SDK_INT) {
                    cb.onError(Lang.fmt(app,
                            "التحديث الجديد يتطلب Android API %d أو أحدث",
                            "New update requires Android API %d or newer",
                            rel.minSdk));
                    return;
                }
                if (rel.versionCode <= cur) {
                    try { UpdateFileProvider.apkFile(app).delete(); } catch (Throwable ignored) { }
                    cb.onUpToDate(currentVersionName(app));
                } else {
                    cb.onUpdateAvailable(rel);
                }
            } catch (Throwable t) {
                Log.w(TAG, "update check failed: " + t);
                cb.onError(Lang.t(app,
                        "تعذر التحقق من التحديثات الآن (تحقق من الاتصال بالإنترنت): ",
                        "Could not check for updates right now (check internet connection): ") + t.getMessage());
            }
        }, "updater-check").start();
    }

    /** Streams APK to private cache and strictly verifies SHA-256 (deletes immediately on mismatch). */
    static void downloadAndVerify(Context ctx, Release rel, DownloadCallback cb) {
        final Context app = ctx.getApplicationContext();
        if (!DOWNLOADING.compareAndSet(false, true)) {
            cb.onError(Lang.t(app,
                    "جاري تنزيل التحديث بالفعل — انتظر قليلًا",
                    "Update download already in progress — please wait"));
            return;
        }
        new Thread(() -> {
            File target = UpdateFileProvider.apkFile(app);
            File dir = target.getParentFile();
            if (dir != null) dir.mkdirs();
            File part = new File(dir, "update.apk.part");
            part.delete();
            target.delete();
            HttpURLConnection conn = null;
            try {
                conn = openFollowingRedirects(rel.apkUrl, APK_READ_TIMEOUT_MS);
                long total = conn.getContentLengthLong();
                if (total > MAX_APK_BYTES) throw new IOException("APK exceeds size limit");
                MessageDigest sha = MessageDigest.getInstance("SHA-256");
                long got = 0;
                int lastPct = -1;
                long lastBytesReported = -262_144L;
                try (InputStream in = conn.getInputStream(); FileOutputStream out = new FileOutputStream(part)) {
                    byte[] buf = new byte[16384];
                    int n;
                    while ((n = in.read(buf)) > 0) {
                        got += n;
                        if (got > MAX_APK_BYTES) throw new IOException("APK exceeds size limit");
                        sha.update(buf, 0, n);
                        out.write(buf, 0, n);
                        if (total > 0) {
                            int pct = (int) Math.min(100, (got * 100L) / total);
                            if (pct != lastPct) {
                                lastPct = pct;
                                cb.onProgress(pct, got, total);
                            }
                        } else if (got - lastBytesReported >= 262_144L) {
                            lastBytesReported = got;
                            cb.onProgress(-1, got, -1);
                        }
                    }
                }
                String actualHex = toHex(sha.digest());
                if (!constantTimeEquals(actualHex, rel.sha256)) {
                    part.delete();
                    target.delete();
                    Log.e(TAG, "APK SHA-256 mismatch! expected=" + rel.sha256 + " actual=" + actualHex);
                    cb.onError(Lang.t(app,
                            "فشل التحقق الأمني (SHA-256 غير مطابق) — تم حذف الملف فورًا للأمان",
                            "Security verification failed (SHA-256 mismatch) — file deleted safely"));
                    return;
                }
                if (!part.renameTo(target)) {
                    part.delete();
                    throw new IOException("could not finalize verified APK");
                }
                cb.onVerified(target);
            } catch (Throwable t) {
                part.delete();
                target.delete();
                Log.w(TAG, "update download failed: " + t);
                cb.onError(Lang.t(app, "فشل تنزيل التحديث: ", "Update download failed: ") + t.getMessage());
            } finally {
                if (conn != null) conn.disconnect();
                DOWNLOADING.set(false);
            }
        }, "updater-dl").start();
    }

    /**
     * Invokes Android's package installer on the verified APK.
     * Returns {@link InstallResult#NEEDS_PERMISSION} (opening Unknown App Sources / Security settings)
     * when install permission must be granted first, {@link InstallResult#NO_HANDLER} if no settings
     * or installer Activity exists, or {@link InstallResult#NO_FILE} if the APK file is missing.
     */
    static InstallResult installVerifiedApkResult(Activity activity, File apkFile) {
        File f = apkFile != null ? apkFile : UpdateFileProvider.apkFile(activity);
        if (!f.isFile()) return InstallResult.NO_FILE;
        if (!activity.getPackageManager().canRequestPackageInstalls()) {
            Uri pkgUri = Uri.parse("package:" + activity.getPackageName());
            Intent[] fallbacks = {
                new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, pkgUri),
                new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES),
                new Intent(Settings.ACTION_SECURITY_SETTINGS),
                new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkgUri),
                new Intent(Settings.ACTION_SETTINGS)
            };
            for (Intent perm : fallbacks) {
                try {
                    perm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    activity.startActivity(perm);
                    return InstallResult.NEEDS_PERMISSION;
                } catch (Throwable ignored) { }
            }
            return InstallResult.NO_HANDLER;
        }
        Intent install = new Intent(Intent.ACTION_VIEW);
        install.setDataAndType(UpdateFileProvider.CONTENT_URI, "application/vnd.android.package-archive");
        install.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            activity.startActivity(install);
            return InstallResult.LAUNCHED;
        } catch (Throwable t) {
            Log.w(TAG, "package installer unavailable: " + t);
            return InstallResult.NO_HANDLER;
        }
    }

    static boolean installVerifiedApk(Activity activity, File apkFile) {
        return installVerifiedApkResult(activity, apkFile) == InstallResult.LAUNCHED;
    }

    static boolean installVerifiedApk(Activity activity) {
        return installVerifiedApk(activity, UpdateFileProvider.apkFile(activity));
    }

    /** Computes file SHA-256 and verifies constant-time equality with expected 64-hex digest. */
    static boolean verifySha256(File file, String expectedHex) throws Exception {
        if (file == null || !file.isFile() || expectedHex == null) return false;
        MessageDigest sha = MessageDigest.getInstance("SHA-256");
        try (FileInputStream in = new FileInputStream(file)) {
            byte[] buf = new byte[16384];
            for (int n; (n = in.read(buf)) > 0; ) sha.update(buf, 0, n);
        }
        return constantTimeEquals(toHex(sha.digest()), expectedHex.trim().toLowerCase(Locale.US));
    }

    private static byte[] httpGetBytes(String urlStr, long maxBytes) throws IOException {
        HttpURLConnection conn = openFollowingRedirects(urlStr, TIMEOUT_MS);
        try (InputStream in = conn.getInputStream(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buf = new byte[4096];
            long total = 0;
            for (int n; (n = in.read(buf)) > 0; ) {
                total += n;
                if (total > maxBytes) throw new IOException("response too large");
                out.write(buf, 0, n);
            }
            return out.toByteArray();
        } finally {
            conn.disconnect();
        }
    }

    private static HttpURLConnection openFollowingRedirects(String urlStr, int readTimeoutMs) throws IOException {
        String current = urlStr;
        for (int hops = 0; hops < 8; hops++) {
            if (!isAllowedUrl(current)) throw new IOException("disallowed URL: " + current);
            URL curUrl = new URL(current);
            HttpURLConnection c = (HttpURLConnection) curUrl.openConnection();
            c.setInstanceFollowRedirects(false);
            c.setConnectTimeout(TIMEOUT_MS);
            c.setReadTimeout(readTimeoutMs);
            c.setRequestProperty("User-Agent", "MusicFilter-TV/2.3.3");
            int code = c.getResponseCode();
            if (code == 301 || code == 302 || code == 303 || code == 307 || code == 308) {
                String loc = c.getHeaderField("Location");
                c.disconnect();
                if (loc == null || loc.isEmpty()) throw new IOException("empty redirect");
                URL nextUrl = new URL(curUrl, loc);
                if ("https".equalsIgnoreCase(curUrl.getProtocol()) && !"https".equalsIgnoreCase(nextUrl.getProtocol())) {
                    throw new IOException("HTTPS to non-HTTPS redirect rejected");
                }
                current = nextUrl.toString();
                continue;
            }
            if (code != 200) {
                c.disconnect();
                throw new IOException("HTTP " + code);
            }
            return c;
        }
        throw new IOException("too many redirects");
    }

    private static String toHex(byte[] b) {
        char[] hex = "0123456789abcdef".toCharArray();
        char[] out = new char[b.length * 2];
        for (int i = 0; i < b.length; i++) {
            int v = b[i] & 0xff;
            out[2 * i] = hex[v >>> 4];
            out[2 * i + 1] = hex[v & 0xf];
        }
        return new String(out);
    }

    private static boolean constantTimeEquals(String a, String b) {
        if (a == null || b == null || a.length() != b.length()) return false;
        int diff = 0;
        for (int i = 0; i < a.length(); i++) diff |= a.charAt(i) ^ b.charAt(i);
        return diff == 0;
    }

    private Updater() {}
}
