package au.family.approvedcalls;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import java.io.File;
import java.io.FileNotFoundException;

/** Hands single message files to Android's own MMS service. Not open to other apps. */
public class FileProvider extends ContentProvider {
    static final String AUTHORITY = "au.family.approvedcalls.files";

    static Uri uri(String name) { return Uri.parse("content://" + AUTHORITY + "/mms/" + name); }

    /** Returns null for any name this app did not make. */
    static File file(Context c, Uri u) {
        String name = u == null ? null : u.getLastPathSegment();
        if (name == null || !name.matches("(in|out|ack)-[0-9a-f-]{36}")) return null;
        File dir = new File(c.getCacheDir(), "mms");
        dir.mkdirs();
        return new File(dir, name);
    }

    @Override
    public ParcelFileDescriptor openFile(Uri u, String mode) throws FileNotFoundException {
        File f = file(getContext(), u);
        if (f == null) throw new FileNotFoundException();
        return ParcelFileDescriptor.open(f, mode.contains("w")
                ? ParcelFileDescriptor.MODE_WRITE_ONLY | ParcelFileDescriptor.MODE_CREATE | ParcelFileDescriptor.MODE_TRUNCATE
                : ParcelFileDescriptor.MODE_READ_ONLY);
    }
    @Override public boolean onCreate() { return true; }
    @Override public Cursor query(Uri u, String[] p, String s, String[] a, String o) { return null; }
    @Override public String getType(Uri u) { return "application/vnd.wap.mms-message"; }
    @Override public Uri insert(Uri u, ContentValues v) { return null; }
    @Override public int delete(Uri u, String s, String[] a) { return 0; }
    @Override public int update(Uri u, ContentValues v, String s, String[] a) { return 0; }
}
