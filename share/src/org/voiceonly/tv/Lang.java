package org.voiceonly.tv;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Locale;
import java.util.Map;

/**
 * 20-language localization helper matching musicfilter.org.
 * On first run (or if legacy "auto" was stored), detects the TV's system language,
 * saves that concrete language, and lets the user freely switch and persist any of the 20 languages.
 */
final class Lang {
    private static final String PREFS = "switch";
    private static final String KEY = "lang";

    static final String[] MODES = new String[]{
            "en", "ar", "es", "fr", "de", "pt", "it", "nl", "pl", "tr",
            "ru", "ur", "fa", "id", "ms", "hi", "bn", "zh", "ja", "ko"
    };

    private static final String[] LABELS = new String[]{
            "English", "العربية", "Español", "Français", "Deutsch", "Português", "Italiano", "Nederlands", "Polski", "Türkçe",
            "Русский", "اردو", "فارسی", "Indonesia", "Melayu", "हिन्दी", "বাংলা", "中文", "日本語", "한국어"
    };

    private static final Object CACHE_LOCK = new Object();
    private static volatile String activeMode = null;
    private static String cachedCode = null;
    private static Map<String, String> cachedMap = null;

    private static boolean isSupported(String code) {
        if (code == null) return false;
        for (String m : MODES) {
            if (m.equals(code)) return true;
        }
        return false;
    }

    /** Detects the TV's system language and maps it to one of the 20 supported codes (default "en"). */
    static String detectSystemLang() {
        String sys = Locale.getDefault().getLanguage();
        if (sys == null || sys.isEmpty()) return "en";
        String low = sys.toLowerCase(Locale.US);
        if ("in".equals(low)) low = "id"; // Legacy Java ISO-639 code for Indonesian
        if (isSupported(low)) return low;
        int dash = low.indexOf('-');
        if (dash > 0) {
            String base = low.substring(0, dash);
            if ("in".equals(base)) base = "id";
            if (isSupported(base)) return base;
        }
        return "en";
    }

    /**
     * Returns the active concrete language code (never "auto").
     * If unset (first run) or legacy "auto", detects TV language once and persists it.
     */
    static String mode(Context c) {
        String cached = activeMode;
        if (cached != null) return cached;
        SharedPreferences sp = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String saved = sp.getString(KEY, null);
        if (isSupported(saved)) {
            activeMode = saved;
            return saved;
        }
        String detected = detectSystemLang();
        activeMode = detected;
        sp.edit().putString(KEY, detected).apply();
        return detected;
    }

    static int modeIndex(Context c) {
        String m = mode(c);
        for (int i = 0; i < MODES.length; i++) {
            if (MODES[i].equals(m)) return i;
        }
        return 0;
    }

    static String modeAt(int index) {
        int n = MODES.length;
        return MODES[((index % n) + n) % n];
    }

    static String shortLabel(Context c, String m) {
        for (int i = 0; i < MODES.length; i++) {
            if (MODES[i].equals(m)) return LABELS[i];
        }
        return "English";
    }

    static void step(Context c, int delta) {
        String next = modeAt(modeIndex(c) + delta);
        activeMode = next;
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, next).commit();
    }

    static boolean isArabic(Context c) {
        return "ar".equals(mode(c));
    }

    static boolean isRtl(Context c) {
        String m = mode(c);
        return "ar".equals(m) || "ur".equals(m) || "fa".equals(m);
    }

    /** Active Locale for language-sensitive case conversion (e.g., Turkish dotted İ). */
    static Locale locale(Context c) {
        return new Locale(mode(c));
    }

    /** Scripts with meaningful uppercase + letter-spacing for micro-eyebrow labels. */
    static boolean usesUppercase(Context c) {
        String m = mode(c);
        return !("ar".equals(m) || "ur".equals(m) || "fa".equals(m)
                || "hi".equals(m) || "bn".equals(m)
                || "zh".equals(m) || "ja".equals(m) || "ko".equals(m));
    }

    private static Map<String, String> loadPack(Context c, String code) {
        synchronized (CACHE_LOCK) {
            if (code.equals(cachedCode) && cachedMap != null) return cachedMap;
            Map<String, String> map = new HashMap<>();
            try (InputStream in = c.getApplicationContext().getAssets().open("lang/" + code + ".json")) {
                ByteArrayOutputStream out = new ByteArrayOutputStream(8192);
                byte[] buf = new byte[4096];
                int r;
                while ((r = in.read(buf)) != -1) out.write(buf, 0, r);
                JSONObject obj = new JSONObject(new String(out.toByteArray(), StandardCharsets.UTF_8));
                Iterator<String> keys = obj.keys();
                while (keys.hasNext()) {
                    String k = keys.next();
                    String v = obj.optString(k, "");
                    if (!v.isEmpty()) map.put(k, v);
                }
            } catch (Throwable ignored) {
                // Fall back gracefully to English strings
            }
            cachedCode = code;
            cachedMap = map;
            return map;
        }
    }

    static String t(Context c, String ar, String en) {
        String m = mode(c);
        if ("en".equals(m)) return en;
        if ("ar".equals(m)) return ar;
        String tr = loadPack(c, m).get(en);
        return (tr != null && !tr.isEmpty()) ? tr : en;
    }

    static String fmt(Context c, String arFmt, String enFmt, Object... args) {
        String tpl = t(c, arFmt, enFmt);
        try {
            return String.format(Locale.US, tpl, args);
        } catch (Throwable ignored) {
            return String.format(Locale.US, enFmt, args);
        }
    }

    static String localizeStatus(Context c, String raw, boolean active) {
        if (raw == null || raw.isEmpty() || "On".equals(raw)) {
            return active
                    ? t(c, "جاري ربط مساعد الصوت المحلي…", "Connecting local audio helper…")
                    : t(c, "جاري تشغيل الفلتر…", "Starting audio filter…");
        }
        if ("Off".equals(raw)) return t(c, "متوقّف", "Off");
        if (raw.startsWith("Starting")) return t(c, "جاري التشغيل…", "Starting…");
        if (raw.contains("Waiting for you to allow")) {
            return t(c,
                    "بانتظار موافقتك على نافذة «السماح بتصحيح USB» في التلفزيون (اختر السماح دائمًا ثم موافق)",
                    "Waiting for you to approve the TV \"Allow USB debugging\" popup (tick Always allow → OK)");
        }
        if (raw.contains("Can't reach")) {
            return t(c,
                    "التصحيح مغلق في التلفزيون — يحتاج التطبيق تفعيل «تصحيح USB» أو «التصحيح اللاسلكي» لكي يتمكن من كتم الموسيقى",
                    "Debugging is OFF — Music Filter needs USB or Wireless Debugging ON so it can mute background music");
        }
        if ("HARDWARE_BLOCKED".equals(raw)) {
            return t(c,
                    "تم الإيقاف الآمن: التلفزيون يفتقد مكوّن الصوت المطلوب أو المعالج أبطأ من العزل الفوري (افتح فحص التلفزيون)",
                    "Blocked safely: TV is missing required audio support or CPU is too slow (open Hardware Check)");
        }
        if ("STUCK_ADB_PROMPT".equals(raw)) {
            return t(c,
                    "نافذة السماح عالقة في التلفزيون — أطفئ تصحيح USB ثم أعد تشغيله في الإعدادات ثم اضغط إعادة الربط",
                    "TV Allow popup is stuck — turn USB Debugging OFF then ON in TV Settings, then press Reconnect");
        }
        if (raw.contains("wasn't allowed")) {
            return t(c,
                    "لم يتم منح صلاحية التصحيح — اضغط إعادة الربط واختر «السماح دائمًا» على نافذة التلفزيون",
                    "Debugging permission was not granted — press Reconnect and choose \"Always allow\" on the TV popup");
        }
        if (raw.contains("Starts when nothing is playing")) {
            return t(c, "سيبدأ تلقائيًا فور إيقاف الفيديو الحالي مؤقتًا", "Will start automatically as soon as playback pauses");
        }
        if (raw.contains("refused audio capture")) {
            return t(c,
                    "رفض التلفزيون صلاحية التقاط الصوت (PROJECT_MEDIA) — اضغط «إعادة الربط» لمنحها من جديد",
                    "TV refused Audio Capture permission (PROJECT_MEDIA) — press Reconnect to grant it again");
        }
        if (raw.startsWith("Can't start")) {
            String detail = raw.contains(":") ? raw.substring(raw.indexOf(':') + 1).trim() : "";
            String base = t(c,
                    "تعذّر بدء خدمة التقاط الصوت (تحتاج صلاحية RECORD_AUDIO و PROJECT_MEDIA)",
                    "Could not start audio filter (needs RECORD_AUDIO & PROJECT_MEDIA permission)");
            return detail.isEmpty() ? base : base + ": " + detail;
        }
        if (raw.startsWith("Set-up failed:")) {
            String detail = raw.substring("Set-up failed:".length()).trim();
            String base = t(c, "فشل منح الصلاحيات", "Permission setup failed");
            return detail.isEmpty() ? base : base + ": " + detail;
        }
        if (raw.startsWith("The helper didn't start:")) {
            String detail = raw.substring("The helper didn't start:".length()).trim();
            String base = t(c, "لم يعمل مساعد كتم الموسيقى المحلي", "Local music-muting helper failed to start");
            return detail.isEmpty() ? base : base + ": " + detail;
        }
        return raw;
    }

    private Lang() {}
}
