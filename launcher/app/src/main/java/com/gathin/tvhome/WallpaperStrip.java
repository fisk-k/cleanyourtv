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
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import java.io.File;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import java.util.function.IntConsumer;

/** Launcher settings' row of wallpaper thumbnails, with "None" after the last picture. */
final class WallpaperStrip extends RecyclerView.Adapter<WallpaperStrip.Holder> {
    static final class Holder extends RecyclerView.ViewHolder {
        final ImageView picture;
        final TextView title;

        Holder(View view) {
            super(view);
            picture = view.findViewById(R.id.picture);
            title = view.findViewById(R.id.title);
            picture.setClipToOutline(true);
        }
    }

    private final RecyclerView list;
    private final List<File> pictures;
    private final List<String> titles;
    private final Bitmap[] thumbnails;
    private final int thumbnailWidth;
    private final IntConsumer onPick;
    /** Told the focused tile's position, or -1 when focus leaves the row. */
    private final IntConsumer onFocus;
    private final ExecutorService decoder = Executors.newSingleThreadExecutor();
    private int selected = -1;

    /** @param titles one name for each picture, then the one for no wallpaper. */
    WallpaperStrip(RecyclerView list, List<File> pictures, List<String> titles, IntConsumer onPick, IntConsumer onFocus) {
        this.list = list;
        this.pictures = pictures;
        this.titles = titles;
        this.onPick = onPick;
        this.onFocus = onFocus;
        thumbnails = new Bitmap[pictures.size()];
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
        list.setItemAnimator(null);
        list.setAdapter(this);
        list.setHorizontalFadingEdgeEnabled(true);
        list.setFadingEdgeLength(Math.round(28 * list.getResources().getDisplayMetrics().density));
    }

    /** Marks a tile as the one in use, without rebinding it: a rebound tile would drop the focus. */
    void select(int position) {
        selected = position;
        for (int i = 0; i < list.getChildCount(); i++) {
            View child = list.getChildAt(i);
            child.setSelected(list.getChildAdapterPosition(child) == position);
        }
    }

    /** Brings the tile in use on screen, with some of the one before it. */
    void showSelected() {
        ((LinearLayoutManager) list.getLayoutManager()).scrollToPositionWithOffset(Math.max(0, selected),
                selected > 0 ? Math.round(60 * list.getResources().getDisplayMetrics().density) : 0);
    }

    void focusSelected() {
        int position = Math.max(0, selected);
        RecyclerView.ViewHolder shown = list.findViewHolderForAdapterPosition(position);
        if (shown == null) showSelected();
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
        return new Holder(LayoutInflater.from(parent.getContext()).inflate(R.layout.item_wallpaper, parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull Holder holder, int position) {
        holder.picture.setTag(position);
        holder.title.setText(position < pictures.size() ? "" : titles.get(position));
        holder.itemView.setContentDescription(titles.get(position));
        holder.itemView.setOnFocusChangeListener((v, focused) -> onFocus.accept(focused ? holder.getBindingAdapterPosition() : -1));
        holder.itemView.setSelected(position == selected);
        holder.itemView.setOnClickListener(v -> onPick.accept(holder.getBindingAdapterPosition()));
        Bitmap ready = position < thumbnails.length ? thumbnails[position] : null;
        holder.picture.setImageBitmap(ready);
        if (ready != null || position >= thumbnails.length || decoder.isShutdown()) return;
        decoder.execute(() -> {
            Bitmap decoded = thumbnails[position];
            Bitmap bitmap = decoded != null ? decoded : thumbnail(pictures.get(position), thumbnailWidth);
            list.post(() -> {
                thumbnails[position] = bitmap;
                // By tag, not by position in the list: a tile kept just off screen comes back without a new bind.
                if (Integer.valueOf(position).equals(holder.picture.getTag())) holder.picture.setImageBitmap(bitmap);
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
