package com.ingsis.snippetManager.parserversion;

import java.io.IOException;
import java.io.InputStream;
import java.util.Properties;

/** Version of the PrintScript parser this engine was built with. */
public final class ParserVersion {

    static final String RESOURCE = "/printscript-version.properties";
    static final String UNKNOWN = "unknown";

    private ParserVersion() {
    }

    /** The build writes it into a resource (see build.gradle). */
    public static String current() {
        try (InputStream in = ParserVersion.class.getResourceAsStream(RESOURCE)) {
            if (in == null) {
                return UNKNOWN;
            }
            Properties properties = new Properties();
            properties.load(in);
            return properties.getProperty("version", UNKNOWN).trim();
        } catch (IOException e) {
            return UNKNOWN;
        }
    }
}
