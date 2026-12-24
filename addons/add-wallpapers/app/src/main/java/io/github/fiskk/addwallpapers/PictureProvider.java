package io.github.fiskk.addwallpapers;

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

/** The pictures handed to the launcher, for reading only and only by who was given their address. */
public final class PictureProvider extends ContentProvider {
    /** Where pictures wait while the screen is open, and where they are lent from once it closes. */
    static File waiting(Context context) {
        return new File(context.getCacheDir(), "waiting");
    }

    static File lent(Context context) {
        return new File(context.getCacheDir(), "lent");
    }

    static Uri address(Context context, File picture) {
        return new Uri.Builder().scheme("content").authority(context.getPackageName() + ".pictures")
                .appendPath(picture.getName()).build();
    }

    private File picture(Uri address) throws FileNotFoundException {
        String name = address.getPathSegments().size() == 1 ? address.getLastPathSegment() : null;
        File folder = lent(getContext());
        File picture = name == null ? null : new File(folder, name);
        if (picture == null || !folder.equals(picture.getParentFile()) || !picture.isFile()) throw new FileNotFoundException();
        return picture;
    }

    @Override
    public boolean onCreate() {
        return true;
    }

    @Override
    public ParcelFileDescriptor openFile(Uri address, String mode) throws FileNotFoundException {
        if (!"r".equals(mode)) throw new FileNotFoundException();
        return ParcelFileDescriptor.open(picture(address), ParcelFileDescriptor.MODE_READ_ONLY);
    }

    @Override
    public Cursor query(Uri address, String[] projection, String selection, String[] args, String sort) {
        MatrixCursor row = new MatrixCursor(new String[] {OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE});
        try {
            File picture = picture(address);
            row.addRow(new Object[] {DropServer.Shelf.called(picture), picture.length()});
        } catch (FileNotFoundException gone) {
            // No row.
        }
        return row;
    }

    @Override
    public String getType(Uri address) {
        return "image/jpeg";
    }

    @Override
    public Uri insert(Uri address, ContentValues values) {
        throw new UnsupportedOperationException();
    }

    @Override
    public int update(Uri address, ContentValues values, String selection, String[] args) {
        throw new UnsupportedOperationException();
    }

    @Override
    public int delete(Uri address, String selection, String[] args) {
        throw new UnsupportedOperationException();
    }
}
