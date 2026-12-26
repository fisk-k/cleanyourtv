package io.github.fiskk.addwallpapers;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.InetAddress;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

public class RemoteServerTest {
    private final List<String> done = new CopyOnWriteArrayList<>();
    private RemoteServer server;
    private String base;

    @Before
    public void open() throws IOException {
        server = new RemoteServer("code", "page".getBytes(StandardCharsets.UTF_8), new RemoteServer.Tv() {
            @Override
            public boolean press(String button) {
                done.add(button);
                return !button.isEmpty();
            }

            @Override
            public boolean write(int erase, String text) {
                done.add(erase + ":" + text);
                return true;
            }
        });
        base = "http://127.0.0.1:" + server.open(InetAddress.getByName("127.0.0.1"), 0) + "/";
    }

    @After
    public void close() {
        server.close();
    }

    private int ask(String method, String path, String body) throws IOException {
        HttpURLConnection line = (HttpURLConnection) new URL(base + path).openConnection();
        line.setRequestMethod(method);
        if (body != null) {
            line.setDoOutput(true);
            line.getOutputStream().write(body.getBytes(StandardCharsets.UTF_8));
        }
        return line.getResponseCode();
    }

    @Test
    public void thePhoneGetsThePageAndPresses() throws IOException {
        assertEquals(200, ask("GET", "code", null));
        assertEquals(200, ask("POST", "code/press?button=up", ""));
        assertEquals(200, ask("POST", "code/write?erase=2", "\u00e1b"));
        assertEquals(java.util.Arrays.asList("up", "2:\u00e1b"), done);
    }

    @Test
    public void whatTheTvCannotDoIsSaid() throws IOException {
        assertEquals(409, ask("POST", "code/press", ""));
    }

    @Test
    public void nobodyGetsInWithoutTheCode() throws IOException {
        for (String path : new String[] {"", "press?button=up", "other/press?button=up", "code2", "code/other"}) assertEquals(path, 404, ask("POST", path, ""));
        assertEquals("a link alone presses nothing", 404, ask("GET", "code/press?button=up", null));
        assertTrue(done.isEmpty());
    }

    @Test
    public void theCodeIsTheWholeOfTheFirstPart() {
        assertEquals("", server.after("/code"));
        assertEquals("/", server.after("/code/"));
        assertEquals("/press", server.after("/code/press"));
        for (String path : new String[] {"", "/", "code", "/cod", "/code2", "//code", "/CODE", "/x/code"}) assertNull(path, server.after(path));
    }

    @Test
    public void oddNumbersAndLongTextsAreHeldBack() throws IOException {
        assertEquals(0, RemoteServer.number("x"));
        assertEquals(0, RemoteServer.number("-3"));
        assertEquals(1000, RemoteServer.number("999999"));
        assertEquals(413, ask("POST", "code/write?erase=0", new String(new char[5000]).replace('\0', 'a')));
        assertTrue(done.isEmpty());
    }
}
