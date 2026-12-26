package com.gathin.tvhome;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.os.Binder;
import android.os.Bundle;
import android.os.Process;

/**
 * Where the add-on that a phone talks to asks for a press or for some text (PhoneRemote). It is for an app signed with this
 * one's key and nobody else, and only while phone_remote is on: whoever may press buttons may do anything on a TV.
 */
public final class RemoteProvider extends ContentProvider {
    @Override
    public boolean onCreate() {
        return true;
    }

    @Override
    public Bundle call(String method, String about, Bundle more) {
        int uid = Binder.getCallingUid();
        if (uid != Process.myUid() && getContext().getPackageManager().checkSignatures(uid, Process.myUid()) != PackageManager.SIGNATURE_MATCH) {
            throw new SecurityException("Only for an add-on with this launcher's key");
        }
        long caller = Binder.clearCallingIdentity();
        try {
            Bundle answer = new Bundle();
            answer.putBoolean("done", "works".equals(method) ? PhoneRemote.works(getContext())
                    : "press".equals(method) ? PhoneRemote.press(getContext(), about)
                    : "write".equals(method) && PhoneRemote.write(getContext(), more == null ? 0 : more.getInt("erase"), about));
            return answer;
        } finally {
            Binder.restoreCallingIdentity(caller);
        }
    }

    @Override public Cursor query(Uri uri, String[] columns, String where, String[] args, String order) { return null; }
    @Override public String getType(Uri uri) { return null; }
    @Override public Uri insert(Uri uri, ContentValues values) { throw new UnsupportedOperationException(); }
    @Override public int update(Uri uri, ContentValues values, String where, String[] args) { throw new UnsupportedOperationException(); }
    @Override public int delete(Uri uri, String where, String[] args) { throw new UnsupportedOperationException(); }
}
