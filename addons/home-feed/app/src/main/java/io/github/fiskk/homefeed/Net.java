package io.github.fiskk.homefeed;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/** One request at a time, on the thread that asks. */
final class Net {
    private Net() {
    }

    /** @param most bytes; an answer longer than this is not waited for */
    static byte[] get(String address, int most) throws IOException {
        HttpURLConnection line = (HttpURLConnection) new URL(address).openConnection();
        line.setConnectTimeout(6_000);
        line.setReadTimeout(8_000);
        line.setRequestProperty("User-Agent", "HomeFeed/1.0");   // Android's own names the TV's model
        try {
            if (line.getResponseCode() != HttpURLConnection.HTTP_OK) throw new IOException("Answered " + line.getResponseCode());
            try (InputStream in = line.getInputStream()) {
                return read(in, most);
            }
        } finally {
            line.disconnect();
        }
    }

    static byte[] read(InputStream in, int most) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] block = new byte[16 * 1024];
        for (int n; (n = in.read(block)) > 0; ) {
            if (out.size() + n > most) throw new IOException("Longer than " + most);
            out.write(block, 0, n);
        }
        return out.toByteArray();
    }
}
