package dev.moddeck.balatro;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;

import java.io.File;
import java.io.FileNotFoundException;

/**
 * Hands the downloaded update APK to the system installer.
 *
 * Android 7 and newer refuse file:// URIs between apps, so the APK is served through this
 * tiny provider instead (no AndroidX FileProvider in this build).
 */
public final class ApkProvider extends ContentProvider {

    static final String AUTHORITY = "dev.moddeck.balatro.apk";
    private static final String MIME = "application/vnd.android.package-archive";

    static File folder(Context context) {
        File dir = new File(context.getFilesDir(), "apk");
        if (!dir.isDirectory()) dir.mkdirs();
        return dir;
    }

    static Uri uriFor(Context context, File file) {
        return new Uri.Builder().scheme("content").authority(AUTHORITY)
            .appendPath(file.getName()).build();
    }

    @Override
    public boolean onCreate() {
        return true;
    }

    @Override
    public String getType(Uri uri) {
        return MIME;
    }

    @Override
    public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        String name = uri.getLastPathSegment();
        if (name == null || name.length() == 0 || name.contains("/") || name.contains("..")) {
            throw new FileNotFoundException("bad APK name");
        }
        File file = new File(folder(getContext()), name);
        if (!file.isFile()) {
            // Mod backups live outside the APK folder but are shared through the same door.
            File backup = new File(Backups.folder(getContext()), name);
            if (backup.isFile()) file = backup;
        }
        if (!file.isFile()) throw new FileNotFoundException(name);
        return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY);
    }

    @Override
    public Cursor query(Uri uri, String[] projection, String selection, String[] selectionArgs,
        String sortOrder) {
        return null;
    }

    @Override
    public Uri insert(Uri uri, ContentValues values) {
        return null;
    }

    @Override
    public int delete(Uri uri, String selection, String[] selectionArgs) {
        return 0;
    }

    @Override
    public int update(Uri uri, ContentValues values, String selection, String[] selectionArgs) {
        return 0;
    }
}
