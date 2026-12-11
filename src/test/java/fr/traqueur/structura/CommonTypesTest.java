package fr.traqueur.structura;

import fr.traqueur.structura.api.Loadable;
import fr.traqueur.structura.api.Structura;
import fr.traqueur.structura.conversion.DurationFormat;
import fr.traqueur.structura.exceptions.StructuraException;
import fr.traqueur.structura.schema.Schema;
import fr.traqueur.structura.schema.Schema.Shape;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.net.URI;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The common JDK value types read without a custom reader.
 */
@DisplayName("Common value types")
class CommonTypesTest {

    public record Server(UUID id, URI endpoint, Path data, BigDecimal price, BigInteger quota,
                         Instant since, Duration timeout) implements Loadable {}

    public record Dates(LocalDate day, LocalDateTime at, Instant instant) implements Loadable {}

    public record Contact(String name, Optional<String> email, Optional<Duration> retry,
                          Optional<List<String>> tags) implements Loadable {}

    public record Timeout(Duration timeout) implements Loadable {}

    @Test
    @DisplayName("reads UUID, URI, Path, BigDecimal, BigInteger, Instant and Duration")
    void readsAll() {
        Server server = Structura.parse("""
                id: 123e4567-e89b-12d3-a456-426614174000
                endpoint: https://api.example.com/v1
                data: /var/lib/app
                price: 19.99
                quota: 123456789012345678901234567890
                since: "2026-01-05T10:15:30Z"
                timeout: 1h30m
                """, Server.class);

        assertEquals(UUID.fromString("123e4567-e89b-12d3-a456-426614174000"), server.id());
        assertEquals(URI.create("https://api.example.com/v1"), server.endpoint());
        assertEquals(Path.of("/var/lib/app"), server.data());
        assertEquals(new BigDecimal("19.99"), server.price());
        assertEquals(new BigInteger("123456789012345678901234567890"), server.quota());
        assertEquals(Instant.parse("2026-01-05T10:15:30Z"), server.since());
        assertEquals(Duration.ofMinutes(90), server.timeout());
    }

    @Test
    @DisplayName("a BigDecimal keeps the digits written, a whole number included")
    void bigDecimalDigits() {
        record Prices(BigDecimal a, BigDecimal b, BigDecimal c) implements Loadable {}
        Prices prices = Structura.parse("a: 0.1\nb: 42\nc: \"1.50\"", Prices.class);
        assertEquals(new BigDecimal("0.1"), prices.a());
        assertEquals(new BigDecimal("42"), prices.b());
        assertEquals(new BigDecimal("1.50"), prices.c());
    }

    @Test
    @DisplayName("unquoted dates, which SnakeYAML reads as timestamps, are read too")
    void unquotedDates() {
        Dates dates = Structura.parse("""
                day: 2026-01-05
                at: 2026-01-05T10:15:30
                instant: 2026-01-05T10:15:30Z
                """, Dates.class);
        assertEquals(LocalDate.of(2026, 1, 5), dates.day());
        assertEquals(LocalDateTime.of(2026, 1, 5, 10, 15, 30), dates.at());
        assertEquals(Instant.parse("2026-01-05T10:15:30Z"), dates.instant());
    }

    @Nested
    @DisplayName("Duration")
    class Durations {

        @ParameterizedTest
        @CsvSource({
                "30s, PT30S", "5m, PT5M", "1h30m, PT1H30M", "2d, PT48H", "250ms, PT0.25S",
                "1h 30m, PT1H30M", "1d2h3m4s5ms, PT26H3M4.005S", "PT45S, PT45S", "pt2m, PT2M", "-PT1S, PT-1S"
        })
        @DisplayName("reads the short form and ISO-8601")
        void reads(String text, String iso) {
            assertEquals(Duration.parse(iso), Structura.parse("timeout: " + text, Timeout.class).timeout());
        }

        @ParameterizedTest
        @ValueSource(strings = {"30", "abc", "30x", "1m1h", "5m5m", "1.5h", "''"})
        @DisplayName("refuses anything else, with the accepted forms")
        void refuses(String text) {
            StructuraException error = assertThrows(StructuraException.class,
                    () -> Structura.parse("timeout: " + text, Timeout.class));
            assertEquals(StructuraException.Kind.WRONG_TYPE, error.kind());
            assertTrue(error.getMessage().contains("not a duration"), error.getMessage());
        }

        @Test
        @DisplayName("a bare number asks for a unit")
        void bareNumber() {
            StructuraException error = assertThrows(StructuraException.class,
                    () -> Structura.parse("timeout: 30", Timeout.class));
            assertTrue(error.getMessage().contains("give it a unit, such as 30s or 30ms"), error.getMessage());
        }

        @ParameterizedTest
        @CsvSource({"PT0S, 0s", "PT30S, 30s", "PT1H30M, 1h30m", "PT48H, 2d", "PT0.25S, 250ms",
                "PT26H3M4.005S, 1d2h3m4s5ms", "PT-1S, PT-1S", "PT0.0000001S, PT0.0000001S"})
        @DisplayName("is written in the short form, ISO-8601 when it has none")
        void format(String iso, String text) {
            assertEquals(text, DurationFormat.format(Duration.parse(iso)));
        }
    }

    @Nested
    @DisplayName("Optional")
    class Optionals {

        @Test
        @DisplayName("an absent or null key is empty, never null, and never missing")
        void absent() {
            Contact contact = Structura.parse("name: Ada\nemail: ~", Contact.class);
            assertEquals(Optional.empty(), contact.email());
            assertEquals(Optional.empty(), contact.retry());
            assertEquals(Optional.empty(), contact.tags());
        }

        @Test
        @DisplayName("a present key is read as the type inside")
        void present() {
            Contact contact = Structura.parse("""
                    name: Ada
                    email: ada@example.com
                    retry: 5s
                    tags: [admin, ops]
                    """, Contact.class);
            assertEquals(Optional.of("ada@example.com"), contact.email());
            assertEquals(Optional.of(Duration.ofSeconds(5)), contact.retry());
            assertEquals(Optional.of(List.of("admin", "ops")), contact.tags());
        }

        @Test
        @DisplayName("a wrong value inside is reported at its key")
        void wrongInside() {
            StructuraException error = assertThrows(StructuraException.class,
                    () -> Structura.parse("name: Ada\nretry: soon", Contact.class));
            assertEquals(Optional.of("retry"), error.path());
        }

        @Test
        @DisplayName("is not required in the schema, and described as the type inside")
        void schema() {
            Map<String, Schema> properties = Structura.schema(Contact.class).properties().stream()
                    .collect(Collectors.toMap(Schema::key, Function.identity()));
            assertTrue(properties.get("name").required());
            assertFalse(properties.get("email").required());
            assertEquals(Shape.TEXT, properties.get("email").shape());
            assertEquals(Shape.DURATION, properties.get("retry").shape());
            assertEquals(Shape.LIST, properties.get("tags").shape());
        }
    }

    @Test
    @DisplayName("the schema knows the common types")
    void schemaShapes() {
        Map<String, Shape> shapes = Structura.schema(Server.class).properties().stream()
                .collect(Collectors.toMap(Schema::key, Schema::shape));
        assertEquals(Map.of("id", Shape.UUID, "endpoint", Shape.URI, "data", Shape.TEXT, "price", Shape.NUMBER,
                "quota", Shape.INTEGER, "since", Shape.INSTANT, "timeout", Shape.DURATION), shapes);

        String json = Structura.schema(Server.class).toJsonSchema();
        assertTrue(json.contains("\"format\": \"uuid\""), json);
        assertTrue(json.contains("\"format\": \"uri\""), json);
        assertTrue(json.contains("\"format\": \"date-time\""), json);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "id: not-a-uuid | is not a UUID",
            "endpoint: 'http://exa mple.com' | is not a URI",
            "price: cheap | is not a number",
            "quota: 1.5 | is not a whole number",
            "since: yesterday | is not an instant"
    })
    @DisplayName("a wrong value says what was expected")
    void wrongValues(String line, String message) {
        String valid = """
                id: 123e4567-e89b-12d3-a456-426614174000
                endpoint: https://example.com
                data: /tmp
                price: 1
                quota: 1
                since: "2026-01-05T10:15:30Z"
                timeout: 1s
                """;
        String key = line.substring(0, line.indexOf(':'));
        String yaml = valid.lines().map(l -> l.startsWith(key + ":") ? line : l).collect(Collectors.joining("\n"));
        StructuraException error = assertThrows(StructuraException.class, () -> Structura.parse(yaml, Server.class));
        assertTrue(error.getMessage().contains(message), error.getMessage());
        assertEquals(Optional.of(key), error.path());
    }
}
