package io.github.fiskk.updates;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.Binder;
import android.os.Process;

import java.io.IOException;

/**
 * /state tells the launcher whether there is a new version, in one row: its name, or null when there is none, and when to ask
 * again. It may go and look, which takes a while.
 */
public final class StateProvider extends ContentProvider {
    @Override
    public boolean onCreate() {
        return true;
    }

    @Override
    public Cursor query(Uri uri, String[] columns, String selection, String[] args, String order) {
        Context context = getContext();
        int uid = Binder.getCallingUid();
        if (uid != Process.myUid() && context.getPackageManager().checkSignatures(uid, Process.myUid()) != PackageManager.SIGNATURE_MATCH) {
            throw new SecurityException("Only for the launcher it was signed with");
        }
        MatrixCursor out = new MatrixCursor(new String[] {"version", "next"});
        long caller = Binder.clearCallingIdentity();
        try {
            Release release = Look.release(context, false);
            boolean ready = release != null && !Look.newer(context, release).isEmpty() && !Look.putOff(context, release);
            out.addRow(new Object[] {ready ? release.version : null, Look.next(context)});
        } catch (IOException never) {
            // Only a look that somebody asked for says so.
        } finally {
            Binder.restoreCallingIdentity(caller);
        }
        return out;
    }

    @Override public String getType(Uri uri) { return null; }
    @Override public Uri insert(Uri uri, ContentValues values) { throw new UnsupportedOperationException(); }
    @Override public int update(Uri uri, ContentValues values, String where, String[] args) { throw new UnsupportedOperationException(); }
    @Override public int delete(Uri uri, String where, String[] args) { throw new UnsupportedOperationException(); }
}
