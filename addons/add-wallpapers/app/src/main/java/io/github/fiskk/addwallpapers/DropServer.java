package io.github.fiskk.addwallpapers;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * The page a phone opens and where it sends its pictures, on the home network and only while the screen with the code
 * is open. Every address begins with that code; any other gets a 404.
 */
final class DropServer extends Door {
    /** Called from the connection's own thread. */
    interface Listener {
        /** A browser has opened the page. */
        void onOpened();

        /** A whole picture is in the folder. */
        void onPicture(File picture);
    }

    static final int PORT = 8765;
    static final int MOST_PICTURES = 50;
    private static final int MOST_BYTES = 10 * 1024 * 1024;
    private static final int MOST_LETTERS = 60;

    private final byte[] page;
    private final Shelf shelf;
    private final Listener listener;

    DropServer(String code, byte[] page, Shelf shelf, Listener listener) {
        super(code);
        this.page = page;
        this.shelf = shelf;
        this.listener = listener;
    }

    @Override
    void respond(Request request, InputStream in, OutputStream out) throws IOException {
        if (request.path.equals("/" + code) || request.path.equals("/" + code + "/")) {
            if (!"GET".equals(request.method) && !"HEAD".equals(request.method)) {
                send(out, "405 Method Not Allowed", "text/plain", new byte[0]);
                return;
            }
            send(out, "200 OK", "text/html; charset=utf-8", "HEAD".equals(request.method) ? new byte[0] : page);
            listener.onOpened();
        } else if (request.path.equals("/" + code + "/picture") && "POST".equals(request.method)) {
            take(request, in, out);
        } else {
            send(out, "404 Not Found", "text/plain", new byte[0]);
        }
    }

    private void take(Request request, InputStream in, OutputStream out) throws IOException {
        if (request.length <= 0) {
            send(out, "411 Length Required", "text/plain", new byte[0]);
            return;
        }
        if (request.length > MOST_BYTES) {
            send(out, "413 Content Too Large", "text/plain", new byte[0]);
            return;
        }
        File picture;
        try {
            picture = shelf.take(in, (int) request.length, request.value("name"));
        } catch (Shelf.Refused refused) {
            if (closed()) return;   // the pictures were taken meanwhile: no answer tells the phone the TV is gone
            send(out, refused.full ? "507 Insufficient Storage" : "415 Unsupported Media Type", "text/plain", new byte[0]);
            return;
        }
        send(out, "200 OK", "text/plain", new byte[0]);
        listener.onPicture(picture);
    }

    /** The folder the pictures wait in until the launcher takes them. */
    static final class Shelf {
        /** A picture that was not kept. */
        static final class Refused extends IOException {
            /** Whether there is no room, rather than something wrong with the picture. */
            final boolean full;

            Refused(boolean full) {
                super(full ? "No room for more" : "Not a JPEG");
                this.full = full;
            }
        }

        private final File folder;
        private int count;
        /** The highest number given to a picture: one that is refused does not free its own. */
        private int last;

        Shelf(File folder) {
            this.folder = folder;
            for (File waiting : pictures()) {
                count++;
                last = Math.max(last, Integer.parseInt(waiting.getName().substring(0, 3)));
            }
        }

        /** The pictures that wait, in the order they came. */
        List<File> pictures() {
            File[] waiting = folder.listFiles((dir, name) -> name.matches("\\d{3} .*\\.jpg"));
            if (waiting == null) return new ArrayList<>();
            Arrays.sort(waiting);
            return new ArrayList<>(Arrays.asList(waiting));
        }

        /** Reads one JPEG of {@code length} bytes: "007 Beach.jpg", or without a name just "007 .jpg". */
        File take(InputStream in, int length, String name) throws IOException {
            int number;
            synchronized (this) {
                if (count >= MOST_PICTURES) throw new Refused(true);
                if (!folder.isDirectory() && !folder.mkdirs()) throw new Refused(true);
                count++;
                number = ++last;
            }
            File part = new File(folder, number + ".tmp");
            boolean kept = false;
            try {
                try (OutputStream out = new FileOutputStream(part)) {
                    if (length < 3 || in.read() != 0xFF || in.read() != 0xD8 || in.read() != 0xFF) throw new Refused(false);
                    out.write(new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF});
                    byte[] block = new byte[16 * 1024];
                    for (int left = length - 3, n; left > 0; left -= n) {
                        n = in.read(block, 0, Math.min(block.length, left));
                        if (n < 0) throw new IOException("Cut short");
                        out.write(block, 0, n);
                    }
                }
                File picture = new File(folder, String.format(Locale.ROOT, "%03d %s.jpg", number, clean(name)));
                kept = part.renameTo(picture);
                if (!kept) throw new Refused(true);
                return picture;
            } finally {
                if (!kept) {
                    part.delete();
                    synchronized (this) {
                        count--;
                    }
                }
            }
        }

        /** What a picture in the folder is called, without its number: "Beach.jpg". */
        static String called(File picture) {
            String name = picture.getName();
            return name.length() > 4 ? name.substring(4) : name;
        }

        static String clean(String name) {
            String plain = name.replaceAll("[\\p{Cntrl}/\\\\:*?\"<>|]+", " ").replaceAll(" +", " ").trim();
            if (plain.codePointCount(0, plain.length()) <= MOST_LETTERS) return plain;
            return plain.substring(0, plain.offsetByCodePoints(0, MOST_LETTERS)).trim();
        }
    }
}
