package org.voiceonly.tv;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;

import java.io.File;
import java.io.FileNotFoundException;

/**
 * Zero-dependency ContentProvider serving strictly the single SHA-256-verified update APK
 * (cache/updates/update.apk) read-only to Android's PackageInstaller.
 */
public class UpdateFileProvider extends ContentProvider {
    static final String AUTHORITY = "org.voiceonly.tv.updater";
    static final Uri CONTENT_URI = Uri.parse("content://" + AUTHORITY + "/update.apk");
    private static final String APK_MIME = "application/vnd.android.package-archive";

    static File apkFile(Context c) {
        File dir = new File(c.getCacheDir(), "updates");
        return new File(dir, "update.apk");
    }

    @Override public boolean onCreate() { return true; }

    @Override public String getType(Uri uri) {
        return "/update.apk".equals(uri.getPath()) ? APK_MIME : null;
    }

    @Override public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        if (!"/update.apk".equals(uri.getPath())) {
            throw new FileNotFoundException("unsupported path");
        }
        if (!"r".equals(mode)) {
            throw new SecurityException("read-only provider");
        }
        File f = apkFile(getContext());
        if (!f.isFile()) {
            throw new FileNotFoundException("no verified update file");
        }
        return ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY);
    }

    @Override public Cursor query(Uri uri, String[] projection, String selection, String[] selectionArgs, String sortOrder) {
        if (!"/update.apk".equals(uri.getPath())) return null;
        File f = apkFile(getContext());
        if (!f.isFile()) return null;
        String[] cols = projection != null && projection.length > 0
                ? projection
                : new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE};
        String[] outCols = new String[cols.length];
        Object[] vals = new Object[cols.length];
        int n = 0;
        for (String c : cols) {
            if (OpenableColumns.DISPLAY_NAME.equals(c)) {
                outCols[n] = OpenableColumns.DISPLAY_NAME;
                vals[n++] = "MusicFilter-Update.apk";
            } else if (OpenableColumns.SIZE.equals(c)) {
                outCols[n] = OpenableColumns.SIZE;
                vals[n++] = f.length();
            }
        }
        String[] finalCols = new String[n];
        Object[] finalVals = new Object[n];
        System.arraycopy(outCols, 0, finalCols, 0, n);
        System.arraycopy(vals, 0, finalVals, 0, n);
        MatrixCursor mc = new MatrixCursor(finalCols, 1);
        mc.addRow(finalVals);
        return mc;
    }

    @Override public Uri insert(Uri uri, ContentValues values) { throw new UnsupportedOperationException(); }
    @Override public int delete(Uri uri, String selection, String[] selectionArgs) { throw new UnsupportedOperationException(); }
    @Override public int update(Uri uri, ContentValues values, String selection, String[] selectionArgs) { throw new UnsupportedOperationException(); }
}
