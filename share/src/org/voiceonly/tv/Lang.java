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
            return ar ? "وافق على رسالة التلفزيون واختر «السماح دائمًا»…" : "Approve the TV popup (tick \"Always allow\")…";
        }
        if (raw.contains("Can't reach")) {
            return ar ? "تحتاج تفعيل التصحيح في إعدادات التلفزيون (USB / Network Debugging)" : "Enable USB / Network Debugging in TV Settings";
        }
        if ("HARDWARE_BLOCKED".equals(raw)) {
            return ar
                    ? "تم إيقاف التشغيل بأمان: التلفزيون غير متوافق أو المعالج أبطأ من العزل الفوري (افتح فحص التلفزيون)"
                    : "Blocked safely: TV is missing required audio support or CPU is too slow (open Hardware Check)";
        }
        if ("STUCK_ADB_PROMPT".equals(raw)) {
            return ar
                    ? "لم تظهر نافذة السماح؟ أطفئ تصحيح USB ثم أعد تشغيله (أو أعد تشغيل التلفزيون) ثم أعد المحاولة"
                    : "No popup? Toggle USB Debugging OFF then ON in Developer Options (or restart TV), then retry";
        }
        if (raw.contains("wasn't allowed")) {
            return ar ? "لم تتم الموافقة على رسالة التلفزيون بعد" : "TV debugging prompt was not approved yet";
        }
        if (raw.contains("Starts when nothing is playing")) {
            return ar ? "سيبدأ تلقائيًا فور إيقاف الفيديو الحالي مؤقتًا" : "Will start automatically as soon as playback pauses";
        }
        if (raw.contains("refused audio capture")) {
            return ar ? "رفض التلفزيون صلاحية التقاط الصوت — أعد «تجهيز الفلتر» مرة أخرى"
                    : "The TV refused audio capture — run Set Up again";
        }
        if (raw.startsWith("Set-up failed:")) {
            String detail = raw.substring("Set-up failed:".length()).trim();
            return ar ? ("فشل الإعداد" + (detail.isEmpty() ? "" : ": " + detail)) : raw;
        }
        if (raw.startsWith("The helper didn't start:")) {
            String detail = raw.substring("The helper didn't start:".length()).trim();
            return ar ? ("لم يعمل مساعد الصوت المحلي" + (detail.isEmpty() ? "" : ": " + detail)) : raw;
        }
        return raw;
    }

    private Lang() {}
}
