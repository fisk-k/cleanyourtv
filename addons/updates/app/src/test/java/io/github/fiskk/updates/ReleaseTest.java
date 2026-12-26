package io.github.fiskk.updates;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public class ReleaseTest {
    private static final String HASH = "ab".repeat(32);
    private static final String TEXT = "version 3.8.1\nsigner " + HASH.toUpperCase() + "\nnote en The volume, in glass\nnote en Two things\nnote es El volumen, de cristal\n"
            + "app com.home 1701 Home.apk 800000 " + HASH + "\napp app.self 3 Self.apk 20000 " + HASH + "\napp app.clock 5 Clock.apk 80000 " + HASH + "\n";

    private static String apps(List<Release.Part> parts) {
        List<String> out = new ArrayList<>();
        for (Release.Part part : parts) out.add(part.app);
        return String.join(" ", out);
    }

    @Test
    public void aWholeTextIsRead() {
        Release release = Release.read(TEXT.replace("\n", "\r\n"));
        assertEquals("3.8.1", release.version);
        assertEquals("written small, as it is compared", HASH, release.signer);
        assertEquals(3, release.parts.size());
        assertEquals("Home.apk", release.parts.get(0).file);
        assertEquals(800_000, release.parts.get(0).size);
        assertEquals("[El volumen, de cristal]", release.notes("es").toString());
        assertEquals("English for a language it was not written in", 2, release.notes("ko").size());
    }

    @Test
    public void halfATextOrAnotherPageIsNoRelease() {
        assertNull(Release.read(null));
        assertNull(Release.read("<html>Sign in to the hotel's Wi-Fi</html>"));
        assertNull("no app", Release.read("version 1\nsigner " + HASH));
        assertNull("not signed by anybody", Release.read(TEXT.replaceAll("signer .*", "")));
        assertNull("a size that is no number", Release.read(TEXT.replace("800000", "80k")));
        assertNull("cut short", Release.read(TEXT.replace(HASH + "\napp app.self", "ab\napp app.self")));
    }

    @Test
    public void aFileIsAlwaysOneBesideTheText() {
        for (String file : new String[] {"../Home.apk", "https://example.org/Home.apk", "a/Home.apk", "Home.exe", ".apk?x=1"}) {
            assertNull(file, Release.read(TEXT.replace("Home.apk", file)));
        }
    }

    @Test
    public void onlyWhatIsNewerThanTheTvsGoesInAndTheLauncherAfterItsAddOns() {
        Release release = Release.read(TEXT);
        Map<String, Long> all = Map.of("com.home", 17L, "app.self", 1L, "app.clock", 4L);
        assertEquals("app.clock com.home app.self", apps(release.newer(app -> all.getOrDefault(app, 0L), "com.home", "app.self")));
        Map<String, Long> some = Map.of("com.home", 1701L, "app.clock", 6L);
        assertTrue("up to date, a clock newer than that, and one that is not on this TV",
                release.newer(app -> some.getOrDefault(app, 0L), "com.home", "app.self").isEmpty());
    }
}
