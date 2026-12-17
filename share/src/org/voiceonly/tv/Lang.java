package org.voiceonly.tv;

import android.content.Context;

import java.util.Locale;

/** Lightweight bilingual Arabic/English helper with instant in-app switching. */
final class Lang {
    private static final String PREFS = "switch";
    private static final String KEY = "lang";
    static final String[] MODES = new String[]{"ar", "en", "auto"};

    static String mode(Context c) {
        return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, "auto");
    }

    static int modeIndex(Context c) {
        String m = mode(c);
        for (int i = 0; i < MODES.length; i++) {
            if (MODES[i].equals(m)) return i;
        }
        return 2;
    }

    static String modeAt(int index) {
        int n = MODES.length;
        return MODES[((index % n) + n) % n];
    }

    static String shortLabel(Context c, String m) {
        if ("ar".equals(m)) return "العربية";
        if ("en".equals(m)) return "English";
        return isArabic(c) ? "تلقائي" : "Auto";
    }

    static void step(Context c, int delta) {
        String next = modeAt(modeIndex(c) + delta);
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, next).commit();
    }

    static boolean isArabic(Context c) {
        String m = mode(c);
        if ("ar".equals(m)) return true;
        if ("en".equals(m)) return false;
        String sys = Locale.getDefault().getLanguage();
        return sys != null && sys.toLowerCase(Locale.US).startsWith("ar");
    }

    static String t(Context c, String ar, String en) {
        return isArabic(c) ? ar : en;
    }

    /** Cycles language so the first click always flips visibly between Arabic and English. */
    static void cycle(Context c) {
        String m = mode(c);
        String next;
        if ("auto".equals(m)) {
            next = isArabic(c) ? "en" : "ar";
        } else if ("ar".equals(m)) {
            next = "en";
        } else {
            next = "auto";
        }
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, next).commit();
    }

    static String modeSummary(Context c) {
        String m = mode(c);
        if ("ar".equals(m)) return "العربية (يدوي) · اضغط OK للتبديل إلى English";
        if ("en".equals(m)) return "English (manual) · Press OK to follow TV language";
        return isArabic(c)
                ? "تلقائي حسب لغة التلفزيون (العربية) · اضغط OK للتبديل إلى English"
                : "Auto from TV language (English) · Press OK to switch to العربية";
    }

    static String localizeStatus(Context c, String raw, boolean active) {
        boolean ar = isArabic(c);
        if (raw == null || raw.isEmpty() || "On".equals(raw)) {
            return active
                    ? (ar ? "جاري ربط مساعد الصوت المحلي…" : "Connecting local audio helper…")
                    : (ar ? "جاري تشغيل الفلتر…" : "Starting audio filter…");
        }
        if ("Off".equals(raw)) return ar ? "متوقّف" : "Off";
        if (raw.startsWith("Starting")) return ar ? "جاري التشغيل…" : "Starting…";
        if (raw.contains("Waiting for you to allow")) {
            return ar
                    ? "بانتظار موافقتك على نافذة «السماح بتصحيح USB» في التلفزيون (اختر السماح دائمًا ثم موافق)"
                    : "Waiting for you to approve the TV \"Allow USB debugging\" popup (tick Always allow → OK)";
        }
        if (raw.contains("Can't reach")) {
            return ar
                    ? "التصحيح مغلق في التلفزيون — يحتاج التطبيق تفعيل «تصحيح USB» أو «التصحيح اللاسلكي» لكي يتمكن من كتم الموسيقى"
                    : "Debugging is OFF — Music Filter needs USB or Wireless Debugging ON so it can mute background music";
        }
        if ("HARDWARE_BLOCKED".equals(raw)) {
            return ar
                    ? "تم الإيقاف الآمن: التلفزيون يفتقد مكوّن الصوت المطلوب أو المعالج أبطأ من العزل الفوري (افتح فحص التلفزيون)"
                    : "Blocked safely: TV is missing required audio support or CPU is too slow (open Hardware Check)";
        }
        if ("STUCK_ADB_PROMPT".equals(raw)) {
            return ar
                    ? "نافذة السماح عالقة في التلفزيون — أطفئ تصحيح USB ثم أعد تشغيله في الإعدادات ثم اضغط إعادة الربط"
                    : "TV Allow popup is stuck — turn USB Debugging OFF then ON in TV Settings, then press Reconnect";
        }
        if (raw.contains("wasn't allowed")) {
            return ar
                    ? "لم يتم منح صلاحية التصحيح — اضغط إعادة الربط واختر «السماح دائمًا» على نافذة التلفزيون"
                    : "Debugging permission was not granted — press Reconnect and choose \"Always allow\" on the TV popup";
        }
        if (raw.contains("Starts when nothing is playing")) {
            return ar ? "سيبدأ تلقائيًا فور إيقاف الفيديو الحالي مؤقتًا" : "Will start automatically as soon as playback pauses";
        }
        if (raw.contains("refused audio capture")) {
            return ar
                    ? "رفض التلفزيون صلاحية التقاط الصوت (PROJECT_MEDIA) — اضغط «إعادة الربط» لمنحها من جديد"
                    : "TV refused Audio Capture permission (PROJECT_MEDIA) — press Reconnect to grant it again";
        }
        if (raw.startsWith("Can't start")) {
            String detail = raw.contains(":") ? raw.substring(raw.indexOf(':') + 1).trim() : "";
            return ar
                    ? ("تعذّر بدء خدمة التقاط الصوت (تحتاج صلاحية RECORD_AUDIO و PROJECT_MEDIA)" + (detail.isEmpty() ? "" : ": " + detail))
                    : ("Could not start audio filter (needs RECORD_AUDIO & PROJECT_MEDIA permission)" + (detail.isEmpty() ? "" : ": " + detail));
        }
        if (raw.startsWith("Set-up failed:")) {
            String detail = raw.substring("Set-up failed:".length()).trim();
            return ar ? ("فشل منح الصلاحيات" + (detail.isEmpty() ? "" : ": " + detail)) : "Permission setup failed" + (detail.isEmpty() ? "" : ": " + detail);
        }
        if (raw.startsWith("The helper didn't start:")) {
            String detail = raw.substring("The helper didn't start:".length()).trim();
            return ar ? ("لم يعمل مساعد كتم الموسيقى المحلي" + (detail.isEmpty() ? "" : ": " + detail)) : "Local music-muting helper failed to start" + (detail.isEmpty() ? "" : ": " + detail);
        }
        return raw;
    }

    private Lang() {}
}
