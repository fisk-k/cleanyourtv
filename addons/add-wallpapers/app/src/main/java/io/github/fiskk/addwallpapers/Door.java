package io.github.fiskk.addwallpapers;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.Closeable;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.SynchronousQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/**
 * What a phone's browser talks to on the home network: a plain HTTP server that is there only while somebody holds it open.
 * Every address begins with a code; what the rest means is for {@link #respond}.
 */
abstract class Door implements Closeable {
    private static final int MOST_HEAD = 16 * 1024;
    /** What an answer is waited for with something still unread. */
    private static final int MOST_LEFT = 10 * 1024 * 1024;
    private static final int PATIENCE_MS = 20_000;
    /** Nothing that looks like something else when it is typed from the TV. */
    private static final String LETTERS = "abcdefghjkmnpqrstuvwxyz23456789";

    final String code;
    private final ThreadPoolExecutor workers =
            new ThreadPoolExecutor(0, 12, 10, TimeUnit.SECONDS, new SynchronousQueue<>());
    private ServerSocket door;

    Door(String code) {
        this.code = code;
    }

    /** Answers one request, on a thread of its own. */
    abstract void respond(Request request, InputStream in, OutputStream out) throws IOException;

    boolean closed() {
        return door == null || door.isClosed();
    }

    /**
     * What an address asks for after the code, "" for nothing more; null when it does not begin with the code. However much of
     * it is right, the answer takes as long.
     */
    String after(String path) {
        int end = path.indexOf('/', 1);
        String said = path.startsWith("/") ? path.substring(1, end < 0 ? path.length() : end) : "";
        if (!MessageDigest.isEqual(said.getBytes(StandardCharsets.ISO_8859_1), code.getBytes(StandardCharsets.ISO_8859_1))) return null;
        return end < 0 ? "" : path.substring(end);
    }

    /** {@code text} as a script says it, safe inside a page: it may be the name an app gives itself. */
    static String quoted(String text) {
        StringBuilder out = new StringBuilder("\"");
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '"' || c == '\\' || c == '<' || c == '&' || c < ' ' || c == '\u2028' || c == '\u2029') out.append(String.format("\\u%04x", (int) c));
            else out.append(c);
        }
        return out.append('"').toString();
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
        }, "door");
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
            for (int read = 0, n; read < MOST_LEFT && (n = in.read(rest)) > 0; ) read += n;
        } catch (IOException gone) {
            // The phone left, or what it said was no HTTP.
        }
    }

    static void send(OutputStream out, String status, String type, byte[] body) throws IOException {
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
}
