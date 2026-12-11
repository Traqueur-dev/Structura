package fr.traqueur.structura.writers;

import fr.traqueur.structura.annotations.defaults.Default;
import fr.traqueur.structura.api.Loadable;
import fr.traqueur.structura.api.Structura;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.math.BigDecimal;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/**
 * {@code saveDefault} writes the value of {@code @Default}, in the form the reader reads back.
 */
@DisplayName("Writer: @Default")
class DefaultAnnotationWriterTest {

    public record Server(@Default("1h30m") Duration timeout,
                         @Default("123e4567-e89b-12d3-a456-426614174000") UUID id,
                         @Default("https://api.example.com") URI endpoint,
                         @Default("19.90") BigDecimal price,
                         @Default("27") int pageSize) implements Loadable {}

    public enum Pool implements Loadable {
        MAIN;

        @Default("10s")
        private Duration timeout;
    }

    @TempDir
    Path dir;

    @Test
    @DisplayName("saveDefault writes each default as the reader reads it")
    void saveDefault() throws Exception {
        Path file = dir.resolve("server.yml");

        Structura.saveDefault(file, Server.class);

        assertEquals("""
                timeout: 1h30m
                id: 123e4567-e89b-12d3-a456-426614174000
                endpoint: https://api.example.com
                price: '19.90'
                page-size: 27
                """, Files.readString(file));
        assertEquals(Structura.parse("{}", Server.class), Structura.load(file, Server.class));
    }

    @Test
    @DisplayName("saveDefaultEnum writes the default of an enum field")
    void saveDefaultEnum() throws Exception {
        Path file = dir.resolve("pools.yml");

        Structura.saveDefaultEnum(file, Pool.class);

        assertEquals("main:\n  timeout: 10s\n", Files.readString(file));
    }
}
