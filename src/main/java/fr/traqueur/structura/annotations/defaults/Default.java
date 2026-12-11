package fr.traqueur.structura.annotations.defaults;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * The default value of a component whose key is absent, written as it would be in the document and read
 * the same way: the same conversion, the same custom readers, the same error when it does not fit.
 *
 * <pre>
 * public record Server(
 *         &#64;Default("30s") Duration timeout,
 *         &#64;Default("https://api.example.com") URI endpoint,
 *         &#64;Default("19.90") BigDecimal price,
 *         &#64;Default("2026-01-01") LocalDate since,
 *         &#64;Default("info") Level level
 * ) implements Loadable {}
 * </pre>
 *
 * <p>It applies to every type read from a single value: text, numbers, booleans, enums, {@code UUID},
 * {@code URI}, {@code Path}, {@code BigDecimal}, {@code BigInteger}, {@code LocalDate}, {@code LocalDateTime},
 * {@code Instant}, {@code Duration}, {@code Optional<T>} of one of them, and any type with a custom reader of
 * text. A text that does not fit the type is reported, at the key, when the key is absent. The other
 * {@code @Default*} annotations, typed, remain; give a component one default annotation only.</p>
 */
@Target({ElementType.PARAMETER, ElementType.FIELD, ElementType.RECORD_COMPONENT})
@Retention(RetentionPolicy.RUNTIME)
public @interface Default {
    /**
     * {@return the default value, as written in the document}
     */
    String value();
}
