package com.ingsis.snippetManager.engine.printscript;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

class ParserVersionTest {

    @Test
    void readsTheVersionOrSaysUnknown() {
        assertNotNull(ParserVersion.current());
        assertEquals(
                "1.2.5",
                ParserVersion.read(
                        new ByteArrayInputStream(
                                "version= 1.2.5 ".getBytes(StandardCharsets.UTF_8))));
        assertEquals(ParserVersion.UNKNOWN, ParserVersion.read(null));
        assertEquals(
                ParserVersion.UNKNOWN,
                ParserVersion.read(
                        new InputStream() {
                            @Override
                            public int read() throws IOException {
                                throw new IOException("roto");
                            }
                        }));
    }
}
