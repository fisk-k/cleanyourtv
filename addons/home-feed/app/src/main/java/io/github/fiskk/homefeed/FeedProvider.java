package io.github.fiskk.homefeed;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.Binder;
import android.os.ParcelFileDescriptor;
import android.os.Process;

import java.io.FileNotFoundException;
import java.io.IOException;
import java.util.List;

/**
 * What the launcher asks for, answered while it waits (it asks from a thread of its own):
 * /weather the sky over the chosen city, from memory with ?known=1; /going what is half watched in any app; /app/PACKAGE
 * what one app lists; /state whether the TV's list may be read and the city; and /picture?of=ADDRESS&amp;high=PIXELS, a file.
 */
public final class FeedProvider extends ContentProvider {
    /** Not among the SDK's own constants. */
    static final String READ = "android.permission.READ_TV_LISTINGS";
    private static final String[] LISTING = {"app", "title", "detail", "kind", "done", "left", "ratio", "picture", "intent", "at"};

    @Override
    public boolean onCreate() {
        return true;
    }

    @Override
    public Cursor query(Uri uri, String[] columns, String selection, String[] args, String order) {
        check();
        Context context = getContext();
        List<String> path = uri.getPathSegments();
        String what = path.isEmpty() ? "" : path.get(0);
        long caller = Binder.clearCallingIdentity();   // the permissions to use are this app's, not the launcher's
        try {
            long now = System.currentTimeMillis();
            switch (what) {
                case "weather":
                    MatrixCursor sky = new MatrixCursor(new String[] {"degrees", "code", "day", "next_code", "next_at", "at", "place"});
                    long[] said = Weather.now(context, !uri.getBooleanQueryParameter("known", false), now);
                    if (said != null) sky.addRow(new Object[] {said[0], said[1], said[2], said[3], said[4], said[5], Weather.place(context)});
                    return sky;
                case "going":
                    return rows(Listings.going(context.getContentResolver(), now));
                case "app":
                    if (path.size() < 2) return rows(java.util.Collections.emptyList());
                    List<Listing> listed = Listings.of(context.getContentResolver(), path.get(1), now);
                    if (listed.isEmpty() && access(context)) Listings.invite(context, path.get(1));
                    return rows(listed);
                case "state":
                    MatrixCursor state = new MatrixCursor(new String[] {"access", "place"});
                    state.addRow(new Object[] {access(context) ? 1 : 0, Weather.place(context)});
                    return state;
                default:
                    throw new IllegalArgumentException("Unknown: " + uri);
            }
        } finally {
            Binder.restoreCallingIdentity(caller);
        }
    }

    private static MatrixCursor rows(List<Listing> all) {
        MatrixCursor out = new MatrixCursor(LISTING, all.size());
        for (Listing one : all) {
            out.addRow(new Object[] {one.app, one.title, one.detail, one.kind, one.done, one.left, one.ratio, one.picture, one.intent, one.when});
        }
        return out;
    }

    static boolean access(Context context) {
        return context.checkSelfPermission(READ) == PackageManager.PERMISSION_GRANTED;
    }

    @Override
    public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        check();
        String address = uri.getQueryParameter("of");
        if (!"r".equals(mode) || address == null || !uri.getPathSegments().equals(java.util.Collections.singletonList("picture"))) {
            throw new FileNotFoundException();
        }
        int high;
        try {
            high = Math.max(32, Math.min(1080, Integer.parseInt(String.valueOf(uri.getQueryParameter("high")))));
        } catch (NumberFormatException e) {
            throw new FileNotFoundException();
        }
        long caller = Binder.clearCallingIdentity();
        try {
            return ParcelFileDescriptor.open(Pictures.get(getContext(), address, high), ParcelFileDescriptor.MODE_READ_ONLY);
        } catch (IOException | OutOfMemoryError failure) {
            android.util.Log.i("HomeFeed", "No picture: " + failure);
            throw new FileNotFoundException();
        } finally {
            Binder.restoreCallingIdentity(caller);
        }
    }

    /** What is watched here, and a way to fetch any address: for nobody but an app signed with this app's key. */
    private void check() {
        int uid = Binder.getCallingUid();
        if (uid == Process.myUid()) return;
        if (getContext().getPackageManager().checkSignatures(uid, Process.myUid()) != PackageManager.SIGNATURE_MATCH) {
            throw new SecurityException("Only for the launcher it was signed with");
        }
    }

    @Override public String getType(Uri uri) { return null; }
    @Override public Uri insert(Uri uri, ContentValues values) { throw new UnsupportedOperationException(); }
    @Override public int update(Uri uri, ContentValues values, String where, String[] args) { throw new UnsupportedOperationException(); }
    @Override public int delete(Uri uri, String where, String[] args) { throw new UnsupportedOperationException(); }
}
