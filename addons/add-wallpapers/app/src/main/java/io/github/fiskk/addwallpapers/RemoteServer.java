package io.github.fiskk.addwallpapers;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;

/** The page that is a remote on the phone, and the presses and letters it sends. */
final class RemoteServer extends Door {
    /** The TV's side of it. Each is called from the connection's own thread, and says whether it could be done. */
    interface Tv {
        boolean press(String button);

        /** Takes {@code erase} letters away from before the cursor of the field that is being written in, and puts {@code text} there. */
        boolean write(int erase, String text);
    }

    static final int PORT = 8766;
    private static final int MOST_TEXT = 4096, MOST_ERASED = 1000;

    private final byte[] page;
    private final Tv tv;

    RemoteServer(String code, byte[] page, Tv tv) {
        super(code);
        this.page = page;
        this.tv = tv;
    }

    @Override
    void respond(Request request, InputStream in, OutputStream out) throws IOException {
        boolean post = "POST".equals(request.method);
        if (request.path.equals("/" + code) && !post) {
            send(out, "200 OK", "text/html; charset=utf-8", page);
        } else if (request.path.equals("/" + code + "/press") && post) {
            tell(out, tv.press(request.value("button")));
        } else if (request.path.equals("/" + code + "/write") && post) {
            if (request.length > MOST_TEXT) {
                send(out, "413 Content Too Large", "text/plain", new byte[0]);
                return;
            }
            tell(out, tv.write(number(request.value("erase")), text(in, (int) Math.max(0, request.length))));
        } else {
            send(out, "404 Not Found", "text/plain", new byte[0]);
        }
    }

    private static void tell(OutputStream out, boolean done) throws IOException {
        send(out, done ? "200 OK" : "409 Conflict", "text/plain", new byte[0]);
    }

    /** 0 for what is no number, and never more than there is any reason for. */
    static int number(String said) {
        try {
            return Math.max(0, Math.min(MOST_ERASED, Integer.parseInt(said)));
        } catch (NumberFormatException none) {
            return 0;
        }
    }

    private static String text(InputStream in, int length) throws IOException {
        byte[] bytes = new byte[length];
        for (int got = 0, n; got < length; got += n) if ((n = in.read(bytes, got, length - got)) < 0) throw new IOException("Cut short");
        return new String(bytes, StandardCharsets.UTF_8);
    }
}
