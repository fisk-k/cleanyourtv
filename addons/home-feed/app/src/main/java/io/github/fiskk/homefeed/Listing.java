package io.github.fiskk.homefeed;

/** One thing an app has put on the TV's list, as the launcher is told of it. */
final class Listing {
    static final int GOING = 0, NEXT = 1, OTHER = 2;

    final String app, title, detail, picture, intent;
    /** {@link #GOING}, {@link #NEXT} or {@link #OTHER}. */
    final int kind;
    /** How much of it has been seen, in thousandths; -1 when the app does not say. */
    final int done;
    /** Milliseconds still to be seen; 0 when the app does not say. */
    final long left;
    /** Width over height of its picture, as the app says it is. */
    final float ratio;
    /** When it was last watched; 0 when the app does not say. */
    final long when;

    Listing(String app, String title, String detail, String picture, String intent, int kind, int done, long left, float ratio, long when) {
        this.app = app;
        this.title = title;
        this.detail = detail;
        this.picture = picture;
        this.intent = intent;
        this.kind = kind;
        this.done = done;
        this.left = left;
        this.ratio = ratio;
        this.when = when;
    }
}
