package org.voiceonly.tv;

import android.content.AttributionSource;
import android.content.ContextWrapper;

/** Who we are to the audio system: Android's own shell app (adb's), which may record the TV's sound. */
public class ShellContext extends ContextWrapper {
    @Override public android.content.Context getApplicationContext() { return this; }

    static final String PACKAGE = "com.android.shell";

    public ShellContext() { super(null); }

    /** Android 11's AudioManager reads resources when it's made (12+ doesn't); the system's are enough. */
    @Override public android.content.res.Resources getResources() { return android.content.res.Resources.getSystem(); }

    @Override public String getPackageName() { return PACKAGE; }
    @Override public String getOpPackageName() { return PACKAGE; }
    @Override public String getAttributionTag() { return null; }
    @Override public android.content.pm.ApplicationInfo getApplicationInfo() {
        android.content.pm.ApplicationInfo info = new android.content.pm.ApplicationInfo();
        info.packageName = PACKAGE;
        info.uid = android.os.Process.myUid();
        info.targetSdkVersion = android.os.Build.VERSION.SDK_INT;
        return info;
    }
    /** Android 14+ (API 34+) AudioManager.setContext() queries context.getDeviceId(). */
    @Override public int getDeviceId() { return android.content.Context.DEVICE_ID_DEFAULT; }
    @Override public AttributionSource getAttributionSource() {
        return new AttributionSource.Builder(android.os.Process.myUid()).setPackageName(PACKAGE).build();
    }
}
