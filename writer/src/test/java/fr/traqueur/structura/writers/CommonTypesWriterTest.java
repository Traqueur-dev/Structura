package fr.traqueur.structura.writers;

import fr.traqueur.structura.api.Loadable;
import fr.traqueur.structura.api.Structura;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.yaml.snakeyaml.Yaml;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The common JDK value types are written in the form the reader reads back.
 */
@DisplayName("Writer: common value types")
class CommonTypesWriterTest {

    public record Server(UUID id, URI endpoint, Path data, BigDecimal price, BigInteger quota,
                         Instant since, Duration timeout, Optional<String> email,
                         Optional<Duration> retry) implements Loadable {}

    public record Defaults(Duration timeout, Optional<String> email) implements Loadable {}

    public record Tags(Optional<List<String>> tags) implements Loadable {}

    @TempDir
    Path dir;

    @Test
    @DisplayName("writes each type as a scalar and reads it back")
    void roundTrip() throws Exception {
        Server server = new Server(UUID.fromString("123e4567-e89b-12d3-a456-426614174000"),
                URI.create("https://api.example.com/v1"), Path.of("data", "app"), new BigDecimal("19.95"),
                new BigInteger("123456789012345678901234567890"), Instant.parse("2026-01-05T10:15:30Z"),
                Duration.ofMinutes(90), Optional.of("ada@example.com"), Optional.of(Duration.ofMillis(250)));
        Path file = dir.resolve("server.yml");

        Structura.write(file, server);

        String text = Files.readString(file);
        Map<String, Object> written = new Yaml().load(text);
        assertEquals("123e4567-e89b-12d3-a456-426614174000", written.get("id"));
        assertEquals("https://api.example.com/v1", written.get("endpoint"));
        assertEquals("1h30m", written.get("timeout"));
        assertEquals("250ms", written.get("retry"));
        assertEquals("ada@example.com", written.get("email"));
        assertTrue(text.contains("price: 19.95"), text);
        assertTrue(text.contains("quota: 123456789012345678901234567890"), text);
        assertEquals(server, Structura.load(file, Server.class));
    }

    @Test
    @DisplayName("an empty Optional is left out")
    void emptyOptional() throws Exception {
        Server server = new Server(UUID.randomUUID(), URI.create("https://example.com"), Path.of("x"),
                BigDecimal.ONE, BigInteger.TWO, Instant.EPOCH, Duration.ZERO, Optional.empty(), Optional.empty());
        Path file = dir.resolve("server.yml");

        Structura.write(file, server);

        Map<String, Object> written = new Yaml().load(Files.readString(file));
        assertFalse(written.containsKey("email"));
        assertFalse(written.containsKey("retry"));
        assertEquals("0s", written.get("timeout"));
        assertEquals(server, Structura.load(file, Server.class));
    }

    @Test
    @DisplayName("saveDefault writes a zero duration and skips an Optional")
    void saveDefault() throws Exception {
        Path file = dir.resolve("defaults.yml");

        Structura.saveDefault(file, Defaults.class);

        Map<String, Object> written = new Yaml().load(Files.readString(file));
        assertEquals(Map.of("timeout", "0s"), written);
        assertEquals(new Defaults(Duration.ZERO, Optional.empty()), Structura.load(file, Defaults.class));
    }

    @Test
    @DisplayName("a whole BigDecimal is written as an integer, not as !!float")
    void wholeBigDecimal() throws Exception {
        Server server = new Server(UUID.randomUUID(), URI.create("https://example.com"), Path.of("x"),
                new BigDecimal("1E+3"), BigInteger.ONE, Instant.EPOCH, Duration.ofDays(1), Optional.empty(),
                Optional.empty());
        Path file = dir.resolve("server.yml");

        Structura.write(file, server);

        String text = Files.readString(file);
        assertTrue(text.contains("price: 1000\n"), text);
        assertEquals(0, new BigDecimal("1000").compareTo(Structura.load(file, Server.class).price()));
    }

    @Test
    @DisplayName("an Optional list is written as the list inside")
    void optionalList() throws Exception {
        Path file = dir.resolve("tags.yml");

        Structura.write(file, new Tags(Optional.of(List.of("a", "b"))));

        assertEquals(Map.of("tags", List.of("a", "b")), new Yaml().load(Files.readString(file)));
    }
}
