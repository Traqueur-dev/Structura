package fr.traqueur.structura.annotations.defaults;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * The default value of a {@code String} component whose key is absent. For any other type read from text,
 * such as a {@code Duration} or a {@code UUID}, use {@link Default @Default}.
 */
@Target({ElementType.PARAMETER, ElementType.FIELD, ElementType.RECORD_COMPONENT})
@Retention(RetentionPolicy.RUNTIME)
public @interface DefaultString {
    /**
     * The default string value.
     *
     * @return the default string value
     */
    String value();
}