package com.gathin.tvhome;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Rect;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.DefaultItemAnimator;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import java.io.File;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import java.util.function.IntConsumer;

/** Launcher settings' row of wallpaper thumbnails, with "None" after the last picture. */
final class WallpaperStrip extends RecyclerView.Adapter<WallpaperStrip.Holder> {
    static final class Holder extends RecyclerView.ViewHolder {
        final ImageView picture;
        final TextView title;
        /** Over a picture marked to be deleted. */
        final View mark;

        Holder(View view) {
            super(view);
            picture = view.findViewById(R.id.picture);
            title = view.findViewById(R.id.title);
            mark = view.findViewById(R.id.mark);
            picture.setClipToOutline(true);
        }
    }

    /** What the remote does to a tile, by its position. */
    interface Listener {
        /** OK. */
        void onPick(int position);

        /** OK held down. */
        void onHold(int position);

        /** It has focus now; -1 when focus leaves the row. */
        void onFocus(int position);
    }

    private static final float MARKED_SIZE = 0.88f;

    private final RecyclerView list;
    /** The activity's lists: it changes them and then calls {@link #changed}. */
    private final List<File> pictures;
    private final List<String> titles;
    /** By file and not by place, which changes when a picture is added or deleted. Filled on the decoder's thread. */
    private final Map<File, Bitmap> thumbnails = new ConcurrentHashMap<>();
    private final Set<File> marked = new HashSet<>();
    private final int thumbnailWidth;
    private final Listener listener;
    private final boolean moves;
    private final ExecutorService decoder = Executors.newSingleThreadExecutor();
    private int selected = -1;
    private boolean marking;
    /** The tile that has focus or had it last; -1 before any had. */
    private int last = -1;

    /**
     * @param titles one name for each picture, then the one for no wallpaper
     * @param moves  whether tiles slide and fade when they change
     */
    WallpaperStrip(RecyclerView list, List<File> pictures, List<String> titles, boolean moves, Listener listener) {
        this.list = list;
        this.pictures = pictures;
        this.titles = titles;
        this.moves = moves;
        this.listener = listener;
        thumbnailWidth = Math.round(160 * list.getResources().getDisplayMetrics().density);
        int margin = Math.round(60 * list.getResources().getDisplayMetrics().density);
        list.setLayoutManager(new LinearLayoutManager(list.getContext(), RecyclerView.HORIZONTAL, false) {
            /** Keeps the focused tile clear of the faded ends, with some of its neighbours in view. */
            @Override
            public boolean requestChildRectangleOnScreen(@NonNull RecyclerView parent, @NonNull View child,
                                                         @NonNull Rect rect, boolean immediate, boolean focusedChildVisible) {
                int before = child.getLeft() - margin, after = child.getRight() + margin - parent.getWidth();
                int dx = before < 0 ? before : Math.max(0, after);
                if (dx == 0) return false;
                if (immediate) parent.scrollBy(dx, 0);
                else parent.smoothScrollBy(dx, 0);
                return true;
            }
        });
        DefaultItemAnimator slide = null;
        if (moves) {
            slide = new DefaultItemAnimator();
            slide.setRemoveDuration(200);
            slide.setMoveDuration(360);
            slide.setAddDuration(320);
        }
        list.setItemAnimator(slide);
        list.setAdapter(this);
        list.setHorizontalFadingEdgeEnabled(true);
        list.setFadingEdgeLength(Math.round(28 * list.getResources().getDisplayMetrics().density));
    }

    /** Marks a tile as the one in use, without rebinding it: a rebound tile would drop the focus. */
    void select(int position) {
        selected = position;
        dressAll(false);
    }

    /** Brings the tile in use on screen, with some of the one before it. */
    void showSelected() {
        bring(Math.max(0, selected));
    }

    private void bring(int position) {
        ((LinearLayoutManager) list.getLayoutManager()).scrollToPositionWithOffset(position,
                position > 0 ? Math.round(60 * list.getResources().getDisplayMetrics().density) : 0);
    }

    void focusSelected() {
        focus(Math.max(0, selected));
    }

    /** Back to the tile that had focus last, or the one in use. */
    void focusAgain() {
        focus(last < 0 ? Math.max(0, selected) : Math.min(last, titles.size() - 1));
    }

    void focus(int position) {
        if (list.findViewHolderForAdapterPosition(position) == null) bring(position);
        list.post(() -> {
            RecyclerView.ViewHolder holder = list.findViewHolderForAdapterPosition(position);
            if (holder != null) holder.itemView.requestFocus();
        });
    }

    /** The focused tile's position, or -1. */
    int focused() {
        View child = list.getFocusedChild();
        return child == null ? -1 : list.getChildAdapterPosition(child);
    }

    /** The picture that has focus or had it last; null for none. */
    File lastPicture() {
        return last >= 0 && last < pictures.size() ? pictures.get(last) : null;
    }

    // ---- marking ------------------------------------------------------------------------------------

    /** Starts choosing pictures to delete, or stops and forgets which were chosen. */
    void mark(boolean on) {
        marking = on;
        marked.clear();
        dressAll(moves);
    }

    boolean marking() {
        return marking;
    }

    /** Marks a picture, or takes its mark off. */
    void toggle(int position) {
        if (!marking || position < 0 || position >= pictures.size()) return;
        File picture = pictures.get(position);
        if (!marked.remove(picture)) marked.add(picture);
        RecyclerView.ViewHolder holder = list.findViewHolderForAdapterPosition(position);
        if (holder != null) dress((Holder) holder, position, moves);
    }

    Set<File> marked() {
        return marked;
    }

    /** The pictures are others than {@code before}: the ones that stay keep their tile and their thumbnail. */
    void changed(List<File> before) {
        thumbnails.keySet().retainAll(pictures);
        for (int i = before.size() - 1; i >= 0; i--) if (!pictures.contains(before.get(i))) notifyItemRemoved(i);
        for (int i = 0; i < pictures.size(); i++) if (!before.contains(pictures.get(i))) notifyItemInserted(i);
    }

    private void dressAll(boolean animate) {
        for (int i = 0; i < list.getChildCount(); i++) {
            Holder holder = (Holder) list.getChildViewHolder(list.getChildAt(i));
            int position = holder.getBindingAdapterPosition();
            if (position >= 0) dress(holder, position, animate);
        }
    }

    /** How a tile stands: in use, marked to go, or, for "None", out of the question while others are marked. */
    private void dress(Holder holder, int position, boolean animate) {
        boolean goes = position < pictures.size() && marked.contains(pictures.get(position));
        String name = titles.get(position);
        holder.itemView.setSelected(!marking && position == selected);
        holder.itemView.setContentDescription(goes
                ? name + ", " + list.getResources().getString(R.string.wallpaper_marked) : name);
        holder.title.setAlpha(marking ? 0.35f : 1f);
        float size = goes ? MARKED_SIZE : 1f;
        if (!animate) {
            holder.picture.animate().cancel();
            holder.mark.animate().cancel();
            holder.picture.setScaleX(size);
            holder.picture.setScaleY(size);
            holder.mark.setScaleX(size);
            holder.mark.setScaleY(size);
            holder.mark.setAlpha(goes ? 1f : 0f);
            return;
        }
        Fluid.of(holder.picture, 420, Fluid.ARRIVE).scaleX(size).scaleY(size).start();
        Fluid.of(holder.mark, 420, Fluid.ARRIVE).scaleX(size).scaleY(size).alpha(goes ? 1f : 0f).start();
    }

    // ---- tiles --------------------------------------------------------------------------------------

    /** Decodes a picture at about {@code width} on the same thread as the tiles. */
    void decode(File picture, int width, Consumer<Bitmap> then) {
        if (decoder.isShutdown()) return;
        decoder.execute(() -> {
            Bitmap bitmap = thumbnail(picture, width);
            list.post(() -> then.accept(bitmap));
        });
    }

    void close() {
        decoder.shutdownNow();
    }

    @Override
    public int getItemCount() {
        return titles.size();
    }

    @NonNull
    @Override
    public Holder onCreateViewHolder(@NonNull ViewGroup parent, int type) {
        Holder holder = new Holder(LayoutInflater.from(parent.getContext()).inflate(R.layout.item_wallpaper, parent, false));
        holder.itemView.setOnClickListener(v -> tell(listener::onPick, holder));
        holder.itemView.setOnLongClickListener(v -> {
            tell(listener::onHold, holder);
            return true;
        });
        holder.itemView.setOnFocusChangeListener((v, focused) -> {
            int position = holder.getBindingAdapterPosition();
            if (focused && position >= 0) last = position;
            listener.onFocus(focused ? position : -1);
        });
        return holder;
    }

    /** A tile on its way out no longer has a position, and nobody hears of it. */
    private static void tell(IntConsumer what, Holder holder) {
        int position = holder.getBindingAdapterPosition();
        if (position >= 0) what.accept(position);
    }

    @Override
    public void onBindViewHolder(@NonNull Holder holder, int position) {
        File picture = position < pictures.size() ? pictures.get(position) : null;
        holder.picture.setTag(picture);
        holder.title.setText(picture != null ? "" : titles.get(position));
        dress(holder, position, false);
        Bitmap ready = picture == null ? null : thumbnails.get(picture);
        holder.picture.setImageBitmap(ready);
        if (ready != null || picture == null || decoder.isShutdown()) return;
        decoder.execute(() -> {
            Bitmap decoded = thumbnails.get(picture);
            Bitmap bitmap = decoded != null ? decoded : thumbnail(picture, thumbnailWidth);
            if (bitmap == null) return;
            thumbnails.put(picture, bitmap);
            list.post(() -> {
                // By tag, not by position in the list: a tile kept just off screen comes back without a new bind.
                if (picture.equals(holder.picture.getTag())) holder.picture.setImageBitmap(bitmap);
            });
        });
    }

    /** About the tile's size and without alpha, so a whole collection takes a couple of megabytes. */
    private static Bitmap thumbnail(File file, int width) {
        try {
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(file.getPath(), options);
            if (options.outWidth <= 0) return null;
            int sample = 1;
            while (options.outWidth / (sample * 2) >= width) sample *= 2;
            options.inJustDecodeBounds = false;
            options.inSampleSize = sample;
            options.inPreferredConfig = Bitmap.Config.RGB_565;
            return BitmapFactory.decodeFile(file.getPath(), options);
        } catch (RuntimeException | OutOfMemoryError unreadable) {
            return null;
        }
    }
}
