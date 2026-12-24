package io.github.fiskk.addwallpapers;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.Closeable;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.SynchronousQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/**
 * The page a phone opens and where it sends its pictures, on the home network and only while the screen with the code
 * is open. Every address begins with that code; any other gets a 404.
 */
final class DropServer implements Closeable {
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
    private static final int MOST_HEAD = 16 * 1024;
    private static final int MOST_LETTERS = 60;
    private static final int PATIENCE_MS = 20_000;
    /** Nothing that looks like something else when it is typed from the TV. */
    private static final String LETTERS = "abcdefghjkmnpqrstuvwxyz23456789";

    private final String code;
    private final byte[] page;
    private final Shelf shelf;
    private final Listener listener;
    private final ThreadPoolExecutor workers =
            new ThreadPoolExecutor(0, 12, 10, TimeUnit.SECONDS, new SynchronousQueue<>());
    private ServerSocket door;

    DropServer(String code, byte[] page, Shelf shelf, Listener listener) {
        this.code = code;
        this.page = page;
        this.shelf = shelf;
        this.listener = listener;
    }

    static String newCode() {
        SecureRandom random = new SecureRandom();
        StringBuilder code = new StringBuilder();
        while (code.length() < 6) code.append(LETTERS.charAt(random.nextInt(LETTERS.length())));
        return code.toString();
    }

    /** Opens the door on {@code address}, at the usual port or, when that is taken, at a free one: the port it got. */
    int open(InetAddress address, int port) throws IOException {
        door = new ServerSocket();
        door.setReuseAddress(true);
        try {
            door.bind(new InetSocketAddress(address, port), 16);
        } catch (IOException taken) {
            door.close();
            door = new ServerSocket(0, 16, address);
        }
        ServerSocket open = door;
        Thread listen = new Thread(() -> {
            while (!open.isClosed()) {
                try {
                    Socket phone = open.accept();
                    try {
                        workers.execute(() -> answer(phone));
                    } catch (RejectedExecutionException busy) {
                        phone.close();
                    }
                } catch (IOException closedOrGone) {
                    // Closed: the loop ends. Otherwise the caller gave up, and the next one is welcome.
                }
            }
        }, "drop-server");
        listen.setDaemon(true);
        listen.start();
        return open.getLocalPort();
    }

    @Override
    public void close() {
        workers.shutdown();
        try {
            if (door != null) door.close();
        } catch (IOException ignored) {
            // It is not listening any more either way.
        }
    }

    private void answer(Socket phone) {
        try (Socket socket = phone) {
            socket.setSoTimeout(PATIENCE_MS);
            InputStream in = new BufferedInputStream(socket.getInputStream());
            OutputStream out = socket.getOutputStream();
            Request request = Request.read(in);
            if (request == null) return;   // browsers open a spare connection and may never use it
            respond(request, in, out);
            out.flush();
            // Closing with something still unread would take the answer back.
            socket.shutdownOutput();
            byte[] rest = new byte[8192];
            for (int read = 0, n; read < MOST_BYTES && (n = in.read(rest)) > 0; ) read += n;
        } catch (IOException gone) {
            // The phone left, or what it said was no HTTP.
        }
    }

    private void respond(Request request, InputStream in, OutputStream out) throws IOException {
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
            if (door.isClosed()) return;   // the pictures were taken meanwhile: no answer tells the phone the TV is gone
            send(out, refused.full ? "507 Insufficient Storage" : "415 Unsupported Media Type", "text/plain", new byte[0]);
            return;
        }
        send(out, "200 OK", "text/plain", new byte[0]);
        listener.onPicture(picture);
    }

    private static void send(OutputStream out, String status, String type, byte[] body) throws IOException {
        String head = "HTTP/1.1 " + status + "\r\nContent-Type: " + type + "\r\nContent-Length: " + body.length
                + "\r\nCache-Control: no-store\r\nX-Content-Type-Options: nosniff\r\nReferrer-Policy: no-referrer"
                + "\r\nContent-Security-Policy: default-src 'none'; img-src blob: data:; style-src 'unsafe-inline';"
                + " script-src 'unsafe-inline'; connect-src 'self'; base-uri 'none'; form-action 'none'; frame-ancestors 'none'"
                + "\r\nConnection: close\r\n\r\n";
        out.write(head.getBytes(StandardCharsets.US_ASCII));
        out.write(body);
    }

    /** The first line and the headers of a request; its body is still to be read. */
    static final class Request {
        final String method;
        final String path;
        private final String query;
        /** The body's length, or -1 when the request does not give it. */
        long length = -1;

        private Request(String method, String target) {
            this.method = method;
            int mark = target.indexOf('?');
            path = mark < 0 ? target : target.substring(0, mark);
            query = mark < 0 ? "" : target.substring(mark + 1);
        }

        /** The value of a name in the address, or "" when it has none or it cannot be read. */
        String value(String name) {
            for (String pair : query.split("&")) {
                if (!pair.startsWith(name + "=")) continue;
                try {
                    return URLDecoder.decode(pair.substring(name.length() + 1), "UTF-8");
                } catch (IOException | IllegalArgumentException unreadable) {
                    return "";
                }
            }
            return "";
        }

        /** Null when the other side closes without a word. Reads from a stream that can be marked. */
        static Request read(InputStream in) throws IOException {
            // Some browsers try https first, and wait for an answer to it unless they are turned away.
            in.mark(1);
            int letter = in.read();
            if (letter < 0) return null;
            if (letter < 'A' || letter > 'Z') throw new IOException("Not HTTP");
            in.reset();
            int[] left = {MOST_HEAD};
            String first = line(in, left);
            if (first == null) return null;
            String[] words = first.split(" ");
            if (words.length != 3 || !words[2].startsWith("HTTP/1.")) throw new IOException("Not HTTP");
            Request request = new Request(words[0], words[1]);
            for (String header; (header = line(in, left)) != null && !header.isEmpty(); ) {
                int colon = header.indexOf(':');
                if (colon < 0 || !header.substring(0, colon).trim().equalsIgnoreCase("Content-Length")) continue;
                try {
                    request.length = Long.parseLong(header.substring(colon + 1).trim());
                } catch (NumberFormatException odd) {
                    throw new IOException("No length", odd);
                }
            }
            return request;
        }

        private static String line(InputStream in, int[] left) throws IOException {
            ByteArrayOutputStream line = new ByteArrayOutputStream();
            for (int c; (c = in.read()) != '\n'; line.write(c)) {
                if (c < 0) {
                    if (line.size() == 0) return null;
                    throw new IOException("Cut short");
                }
                if (--left[0] < 0) throw new IOException("Too long");
            }
            String text = new String(line.toByteArray(), StandardCharsets.ISO_8859_1);
            return text.endsWith("\r") ? text.substring(0, text.length() - 1) : text;
        }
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
