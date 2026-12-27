package org.geysermc.hydraulic.mixin.converter;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import org.geysermc.pack.util.CleanProperties;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.lang.invoke.MethodHandles;
import java.lang.reflect.Modifier;

import static org.junit.jupiter.api.Assertions.*;

class LanguageExportMixinTest {
    // Mixin requires a private static handler. Invoke the actual handler without transforming game classes.
    private static void store(CleanProperties properties, OutputStream file, String comments,
                              Operation<Void> original) throws Throwable {
        var type = LanguageExportMixin.class;
        var method = type.getDeclaredMethod("hydraulic$store", CleanProperties.class,
                OutputStream.class, String.class, Operation.class);
        assertTrue(Modifier.isPrivate(method.getModifiers()) && Modifier.isStatic(method.getModifiers()));
        MethodHandles.privateLookupIn(type, MethodHandles.lookup()).unreflect(method)
                .invokeExact(properties, file, comments, original);
    }

    private static class Sink extends ByteArrayOutputStream {
        int writes;
        int closes;

        @Override public void write(int b) { writes++; super.write(b); }
        @Override public void write(byte[] b, int off, int len) { writes++; super.write(b, off, len); }
        @Override public void close() throws IOException { closes++; super.close(); }
    }

    @Test
    void preservesBytesAcrossBuffersAndClosesEachFile() throws Throwable {
        var properties = new CleanProperties();
        checkExport(properties);
        properties.put("item.example.name", "水 = café!\n#𝄞\\");
        checkExport(properties);
        properties.put("item.example.long", "Åあ".repeat(20000));
        checkExport(properties);
    }

    private static void checkExport(CleanProperties properties) throws Throwable {
        var expected = new ByteArrayOutputStream();
        properties.store(expected, null);
        var file = new Sink();
        store(properties, file, null, args -> {
            assertSame(properties, args[0]);
            assertNull(args[2]);
            assertDoesNotThrow(() -> properties.store((OutputStream) args[1], (String) args[2]));
            return null;
        });
        assertArrayEquals(expected.toByteArray(), file.toByteArray());
        assertEquals(1, file.closes);
        if (file.size() > 8192) assertTrue(file.writes < file.size() / 1024, "expected batched writes");
    }

    @Test
    void closesTheFileAndPreservesSerializerFailures() {
        var file = new Sink();
        var failure = new IllegalStateException("serializer stopped");
        assertSame(failure, assertThrows(IllegalStateException.class, () ->
                store(new CleanProperties(), file, "comment", args -> {
                    assertEquals("comment", args[2]);
                    throw failure;
                })));
        assertEquals(1, file.closes);
    }

    @Test
    void finalWriteFailuresReachThePackBuilder() {
        var failure = new IOException("write failed");
        var file = new OutputStream() {
            @Override public void write(int b) throws IOException { throw failure; }
        };
        assertSame(failure, assertThrows(IOException.class, () ->
                store(new CleanProperties(), file, null, args -> {
                    assertDoesNotThrow(() -> ((OutputStream) args[1]).write(1));
                    return null;
                })));
    }
}
