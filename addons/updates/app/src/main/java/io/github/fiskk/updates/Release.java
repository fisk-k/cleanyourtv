package io.github.fiskk.updates;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.function.ToLongFunction;

/**
 * What a published version says of itself, in a small text beside its APKs (myglass.txt, written by release.py):
 *
 * version 3.8.1
 * signer the certificate its APKs are signed with, as SHA-256
 * note en What is new, in one line
 * app com.example.app 1701 File.apk 812345 its SHA-256
 */
final class Release {
    /** One APK. */
    static final class Part {
        final String app, file, hash;
        final long code;
        final int size;

        Part(String app, long code, String file, int size, String hash) {
            this.app = app;
            this.code = code;
            this.file = file;
            this.size = size;
            this.hash = hash;
        }
    }

    final String version, signer;
    final List<Part> parts;
    private final List<String> notes;

    private Release(String version, String signer, List<String> notes, List<Part> parts) {
        this.version = version;
        this.signer = signer;
        this.notes = notes;
        this.parts = parts;
    }

    /** null for a text that is not a whole one: a page of a hotel's Wi-Fi, or half a file. */
    static Release read(String text) {
        String version = null, signer = null;
        List<String> notes = new ArrayList<>();
        List<Part> parts = new ArrayList<>();
        for (String line : text == null ? new String[0] : text.split("\r?\n")) {
            String[] word = line.trim().split(" +");
            if (line.startsWith("version ") && word.length == 2) version = word[1];
            else if (line.startsWith("signer ") && word.length == 2) signer = word[1].toLowerCase(Locale.ROOT);
            else if (line.startsWith("note ") && word.length > 2) notes.add(line.trim().substring(5));
            else if (line.startsWith("app ") && word.length == 6) {
                try {
                    long code = Long.parseLong(word[2]);
                    int size = Integer.parseInt(word[4]);
                    // A file beside this one, and nowhere else.
                    if (code < 1 || size < 1 || !word[3].matches("[A-Za-z0-9._-]+\\.apk") || !word[5].matches("[0-9a-fA-F]{64}")) return null;
                    parts.add(new Part(word[1], code, word[3], size, word[5].toLowerCase(Locale.ROOT)));
                } catch (NumberFormatException damaged) {
                    return null;
                }
            }
        }
        return version == null || signer == null || parts.isEmpty() ? null : new Release(version, signer, notes, parts);
    }

    /** What is new, in {@code language} when it was written in it, else in English. */
    List<String> notes(String language) {
        for (String one : new String[] {language, "en"}) {
            List<String> out = new ArrayList<>();
            for (String note : notes) if (note.startsWith(one + " ")) out.add(note.substring(one.length() + 1).trim());
            if (!out.isEmpty()) return out;
        }
        return Collections.emptyList();
    }

    /**
     * The parts that are newer than what the TV has, in the order they go in: the launcher after its add-ons, and this app,
     * which Android closes to replace, at the very end. Nothing that is not on the TV yet is put there.
     *
     * @param installed the version an app has on this TV; 0 when it is not there, or is somebody else's
     */
    List<Part> newer(ToLongFunction<String> installed, String launcher, String self) {
        List<Part> out = new ArrayList<>();
        for (Part part : parts) {
            long has = installed.applyAsLong(part.app);
            if (has > 0 && part.code > has) out.add(part);
        }
        out.sort(Comparator.comparingInt(part -> part.app.equals(self) ? 2 : part.app.equals(launcher) ? 1 : 0));
        return out;
    }
}
