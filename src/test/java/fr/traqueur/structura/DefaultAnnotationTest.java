package fr.traqueur.structura;

import fr.traqueur.structura.annotations.Options;
import fr.traqueur.structura.annotations.defaults.Default;
import fr.traqueur.structura.api.Loadable;
import fr.traqueur.structura.api.Structura;
import fr.traqueur.structura.exceptions.StructuraException;
import fr.traqueur.structura.schema.Schema;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.net.URI;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

/**
 * {@code @Default} gives an absent key a value written as in the document.
 */
@DisplayName("@Default")
class DefaultAnnotationTest {

    public enum Level { DEBUG, INFO, WARN_ONLY }

    public record Server(
            @Default("30s") Duration timeout,
            @Default("123e4567-e89b-12d3-a456-426614174000") UUID id,
            @Default("https://api.example.com") URI endpoint,
            @Default("data/app") Path data,
            @Default("19.90") BigDecimal price,
            @Default("123456789012345678901234567890") BigInteger quota,
            @Default("2026-01-01") LocalDate since,
            @Default("2026-01-01T08:30:00") LocalDateTime opens,
            @Default("2026-01-01T08:30:00Z") Instant created,
            @Default("27") int pageSize,
            @Default("0.5") double ratio,
            @Default("true") boolean enabled,
            @Default("warn-only") Level level,
            @Default("hello") String greeting,
            @Default("5m") Optional<Duration> retry
    ) implements Loadable {}

    public record Wrong(@Default("soon") Duration timeout) implements Loadable {}

    public record Nested(@Options(optional = true) Wrong inner) implements Loadable {}

    @Test
    @DisplayName("an absent key takes the text of @Default, read as a value of the document")
    void absent() {
        Server server = Structura.parse("{}", Server.class);

        assertEquals(Duration.ofSeconds(30), server.timeout());
        assertEquals(UUID.fromString("123e4567-e89b-12d3-a456-426614174000"), server.id());
        assertEquals(URI.create("https://api.example.com"), server.endpoint());
        assertEquals(Path.of("data/app"), server.data());
        assertEquals(new BigDecimal("19.90"), server.price(), "the digits of the text are kept");
        assertEquals(new BigInteger("123456789012345678901234567890"), server.quota());
        assertEquals(LocalDate.of(2026, 1, 1), server.since());
        assertEquals(LocalDateTime.of(2026, 1, 1, 8, 30), server.opens());
        assertEquals(Instant.parse("2026-01-01T08:30:00Z"), server.created());
        assertEquals(27, server.pageSize());
        assertEquals(0.5, server.ratio());
        assertTrue(server.enabled());
        assertEquals(Level.WARN_ONLY, server.level());
        assertEquals("hello", server.greeting());
        assertEquals(Optional.of(Duration.ofMinutes(5)), server.retry());
    }

    @Test
    @DisplayName("a present key wins over the default")
    void present() {
        Server server = Structura.parse("timeout: 1h\npage-size: 10", Server.class);
        assertEquals(Duration.ofHours(1), server.timeout());
        assertEquals(10, server.pageSize());
    }

    @Test
    @DisplayName("a text that does not fit the type is reported at the key")
    void wrongText() {
        StructuraException error = assertThrows(StructuraException.class, () -> Structura.parse("{}", Wrong.class));
        assertEquals(StructuraException.Kind.WRONG_TYPE, error.kind());
        assertEquals(Optional.of("timeout"), error.path());
        assertTrue(error.getMessage().contains("not a duration"), error.getMessage());

        StructuraException nested = assertThrows(StructuraException.class,
                () -> Structura.parse("inner: {}", Nested.class));
        assertEquals(Optional.of("inner.timeout"), nested.path());
    }

    @Test
    @DisplayName("the schema shows the default as written, a number as a number")
    void schema() {
        Map<String, Object> defaults = Structura.schema(Server.class).properties().stream()
                .filter(property -> property.defaultValue().isPresent())
                .collect(Collectors.toMap(Schema::key, property -> property.defaultValue().get()));

        assertEquals("30s", defaults.get("timeout"));
        assertEquals(27, defaults.get("page-size"));
        assertEquals(true, defaults.get("enabled"));
        assertEquals(new BigDecimal("19.90"), defaults.get("price"));
        assertFalse(Structura.schema(Server.class).properties().getFirst().required());

        String json = Structura.schema(Server.class).toJsonSchema();
        assertTrue(json.contains("\"default\": \"30s\""), json);
        assertTrue(json.contains("\"default\": 27"), json);
    }

    public enum Pool implements Loadable {
        MAIN, BACKUP;

        @Default("10s")
        private Duration timeout;
        @Default("4")
        private int size;

        public Duration timeout() { return timeout; }
        public int size() { return size; }
    }

    @Test
    @DisplayName("a field of a configurable enum takes its @Default too")
    void enumField() {
        Structura.parseEnum("main:\n  size: 8\nbackup: {}", Pool.class);
        assertEquals(Duration.ofSeconds(10), Pool.MAIN.timeout());
        assertEquals(8, Pool.MAIN.size());
        assertEquals(4, Pool.BACKUP.size());
    }
}
