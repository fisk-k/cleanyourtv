package io.github.fiskk.addwallpapers;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.net.InetAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

/** The server as a phone meets it: over a real connection on this machine. */
public class DropServerTest {
    private File folder;
    private DropServer server;
    private int port;
    private int opened;
    private final List<String> arrived = Collections.synchronizedList(new ArrayList<>());

    @Before
    public void open() throws IOException {
        folder = new File(Files.createTempDirectory("drop").toFile(), "waiting");
        start();
    }

    private void start() throws IOException {
        server = new DropServer("abc234", "<page>".getBytes(StandardCharsets.UTF_8), new DropServer.Shelf(folder), new DropServer.Listener() {
            @Override public void onOpened() { opened++; }
            @Override public void onPicture(File picture) { arrived.add(DropServer.Shelf.called(picture)); }
        });
        port = server.open(InetAddress.getLoopbackAddress(), 0);
    }

    @After
    public void close() {
        server.close();
    }

    private static byte[] jpeg(int length) {
        byte[] picture = new byte[length];
        for (int i = 0; i < length; i++) picture[i] = (byte) (i * 31);
        picture[0] = picture[2] = (byte) 0xFF;
        picture[1] = (byte) 0xD8;
        return picture;
    }

    /** Everything the server says to a request, or "" when it hangs up. */
    private String ask(String head, byte[] body) throws IOException {
        try (Socket phone = new Socket(InetAddress.getLoopbackAddress(), port)) {
            phone.setSoTimeout(5000);
            phone.getOutputStream().write((head + "\r\n\r\n").getBytes(StandardCharsets.ISO_8859_1));
            phone.getOutputStream().write(body);
            phone.getOutputStream().flush();
            phone.shutdownOutput();
            ByteArrayOutputStream answer = new ByteArrayOutputStream();
            InputStream in = phone.getInputStream();
            for (int c; (c = in.read()) >= 0; ) answer.write(c);
            return new String(answer.toByteArray(), StandardCharsets.UTF_8);
        }
    }

    private String post(String name, byte[] picture) throws IOException {
        return ask("POST /abc234/picture?name=" + name + " HTTP/1.1\r\ncontent-length: " + picture.length, picture);
    }

    private static void assertStatus(String status, String answer) {
        assertTrue(answer, answer.startsWith("HTTP/1.1 " + status + " "));
    }

    @Test
    public void thePageIsThereOnlyForWhoHasTheCode() throws IOException {
        String page = ask("GET /abc234 HTTP/1.1\r\nHost: tv", new byte[0]);
        assertStatus("200", page);
        assertTrue(page, page.endsWith("\r\n\r\n<page>"));
        assertStatus("200", ask("GET /abc234/ HTTP/1.1", new byte[0]));
        for (String other : new String[] {"/", "/abc235", "/abc234x", "/favicon.ico", "/abc234/other", "//abc234", "/ABC234"}) {
            assertStatus("404", ask("GET " + other + " HTTP/1.1", new byte[0]));
        }
        assertStatus("404", ask("POST /picture?name=x HTTP/1.1\r\nContent-Length: 9", jpeg(9)));
        assertEquals(2, opened);
    }

    @Test
    public void aPictureArrivesWholeUnderItsName() throws IOException {
        byte[] picture = jpeg(300_000);
        assertStatus("200", post("Playa%20de%20%C3%91u%C3%B1oa%2F..%5C%22", picture));
        assertEquals(Collections.singletonList("Playa de \u00D1u\u00F1oa ...jpg"), arrived);
        File kept = new DropServer.Shelf(folder).pictures().get(0);
        assertEquals("001 Playa de \u00D1u\u00F1oa ...jpg", kept.getName());
        assertArrayEquals(picture, Files.readAllBytes(kept.toPath()));
        assertStatus("200", post("", jpeg(3)));
        assertEquals("002 .jpg", new DropServer.Shelf(folder).pictures().get(1).getName());
    }

    @Test
    public void whatIsNoPictureLeavesNothing() throws IOException {
        assertStatus("415", post("x", "GIF89a....".getBytes(StandardCharsets.US_ASCII)));
        assertStatus("415", post("x", new byte[] {(byte) 0xFF, (byte) 0xD8}));
        assertStatus("411", ask("POST /abc234/picture?name=x HTTP/1.1", new byte[0]));
        assertStatus("413", ask("POST /abc234/picture?name=x HTTP/1.1\r\nContent-Length: 10485761", jpeg(20)));
        assertEquals("cut short, it gets no answer", "",
                ask("POST /abc234/picture?name=x HTTP/1.1\r\nContent-Length: 500", jpeg(100)));
        assertEquals("", ask("nonsense", new byte[0]));
        assertEquals("", ask("GET /abc234 HTTP/1.1\r\nX: " + String.join("", Collections.nCopies(20_000, "x")), new byte[0]));
        assertTrue(arrived.isEmpty());
        assertEquals(0, folder.list().length);
        assertStatus("200", post("x", jpeg(20)));
    }

    @Test(timeout = 4000)
    public void aBrowserThatTriesHttpsFirstIsTurnedAwayAtOnce() throws IOException {
        try (Socket phone = new Socket(InetAddress.getLoopbackAddress(), port)) {
            phone.setSoTimeout(3000);
            phone.getOutputStream().write(new byte[] {0x16, 3, 1, 2, 0, 1, 0, 1, (byte) 0xFC, 3, 3});
            int answer;
            try {
                answer = phone.getInputStream().read();
            } catch (java.net.SocketException reset) {
                answer = -1;
            }
            assertEquals(-1, answer);
        }
    }

    @Test
    public void picturesThatWaitedComeBackAndTheNextGoAfterThem() throws IOException {
        post("a", jpeg(20));
        post("b", jpeg(20));
        assertTrue(new File(folder, "001 a.jpg").delete());
        server.close();
        start();
        assertStatus("200", post("b", jpeg(30)));
        List<String> names = new ArrayList<>();
        for (File picture : new DropServer.Shelf(folder).pictures()) names.add(picture.getName());
        assertEquals(Arrays.asList("002 b.jpg", "003 b.jpg"), names);
    }

    @Test
    public void aShelfHoldsFifty() throws IOException {
        DropServer.Shelf shelf = new DropServer.Shelf(folder);
        for (int i = 0; i < 50; i++) shelf.take(new ByteArrayInputStream(jpeg(9)), 9, "p");
        server.close();
        start();
        assertStatus("507", post("one%20more", jpeg(20)));
        assertEquals(50, folder.list().length);
    }

    @Test
    public void namesAreCutBetweenLetters() {
        String smile = "\uD83D\uDE42";
        assertEquals(String.join("", Collections.nCopies(60, smile)),
                DropServer.Shelf.clean(String.join("", Collections.nCopies(80, smile))));
        assertEquals("a b", DropServer.Shelf.clean("  a\n\t/ b  "));
    }

    @Test
    public void codesAreEasyToTypeAndNeverTheSame() {
        String code = DropServer.newCode();
        assertTrue(code, code.matches("[a-hjkmnp-z2-9]{6}"));
        assertNotEquals(code, DropServer.newCode());
    }

    @Test
    public void aHomeAddressBeatsTheOthers() throws IOException {
        InetAddress home = InetAddress.getByName("192.168.1.50");
        assertTrue(HomeNetwork.rank("eth0", home) > HomeNetwork.rank("wlan0", home));
        assertTrue(HomeNetwork.rank("wlan0", home) > HomeNetwork.rank("wlan0", InetAddress.getByName("100.64.0.2")));
        assertEquals(0, HomeNetwork.rank("tun0", InetAddress.getByName("10.8.0.2")));
        assertEquals(0, HomeNetwork.rank("p2p-wlan0-0", InetAddress.getByName("192.168.49.1")));
        assertEquals(0, HomeNetwork.rank("wlan0", InetAddress.getByName("169.254.3.4")));
        assertEquals(0, HomeNetwork.rank("wlan0", InetAddress.getByName("fe80::1")));
    }

    @Test
    public void whatAnAppIsCalledCannotLeaveItsPlaceInThePage() {
        assertEquals("\"Spotify\"", DropServer.quoted("Spotify"));
        assertEquals("\"\\u003c/script>\\u0022\\u005c\\u000a\"", DropServer.quoted("</script>\"\\\n"));
        assertEquals("\"\"", DropServer.quoted(""));
    }
}
