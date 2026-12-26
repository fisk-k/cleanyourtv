package io.github.fiskk.homefeed;

import android.app.Activity;
import android.os.Bundle;

/** Nothing but Android's own question, whether this app may read what the others have put on the TV's list. */
public final class AccessActivity extends Activity {
    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (FeedProvider.access(this)) finish();
        else if (state == null) requestPermissions(new String[] {FeedProvider.READ}, 1);
    }

    @Override
    public void onRequestPermissionsResult(int request, String[] permissions, int[] answers) {
        setResult(FeedProvider.access(this) ? RESULT_OK : RESULT_CANCELED);
        finish();
    }
}
