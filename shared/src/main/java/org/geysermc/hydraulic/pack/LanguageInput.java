package org.geysermc.hydraulic.pack;

import com.google.gson.JsonObject;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import net.kyori.adventure.key.Key;

import java.io.BufferedInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;

/** Bounded retry for flat locale tables. Normal parsing is always tried first. */
public final class LanguageInput extends BufferedInputStream {
    private static final int LIMIT = 2 * 1024 * 1024;
    private final Key key;

    public LanguageInput(InputStream input, Key key) {
        super(input);
        this.key = key;
        mark(LIMIT + 1);
    }

    public Key key() {
        return key;
    }

    public JsonObject recover() throws IOException {
        reset();
        byte[] bytes = readNBytes(LIMIT + 1);
        if (bytes.length > LIMIT) return null;
        String file = new String(bytes, StandardCharsets.UTF_8).strip();
        if (file.startsWith("\uFEFF")) file = file.substring(1).stripLeading();
        if (!file.startsWith("{") || !file.endsWith("}")) return null;
        JsonObject result = new JsonObject();
        int skipped = 0;
        for (var lines = file.substring(1, file.length() - 1).lines().iterator(); lines.hasNext();) {
            String line = lines.next().strip();
            if (line.isEmpty() || line.startsWith("//")) continue;
            if (!line.startsWith("\"")) return null;
            if (line.endsWith(",")) line = line.substring(0, line.length() - 1);
            // Recover only complete single-line string entries. In particular, do
            // not append a guessed translation to a value with an unterminated quote.
            try (var entry = new JsonReader(new StringReader("{" + line + "}"))) {
                entry.beginObject();
                var name = entry.nextName();
                if (entry.peek() != JsonToken.STRING) return null;
                var value = entry.nextString();
                entry.endObject();
                if (entry.peek() != JsonToken.END_DOCUMENT) return null;
                result.addProperty(name, value);
            } catch (IOException | IllegalStateException invalidEntry) {
                if (++skipped > 8) return null;
            }
        }
        return result.size() < 2 || result.size() <= skipped ? null : result;
    }
}
