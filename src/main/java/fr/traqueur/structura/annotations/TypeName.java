package fr.traqueur.structura.annotations;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * The name a sub-type of a {@link Polymorphic} interface is known by in the document: the value of the
 * discriminator key, or the key itself with {@code useKey}.
 *
 * <p>Without it, a sub-type is known by its simple name in lowercase ({@code S3Backend → s3backend}). It
 * applies when the sub-type is found from the {@code permits} clause of a sealed interface, and when it is
 * registered with {@link fr.traqueur.structura.registries.PolymorphicRegistry#register(Class)}; a name given
 * to {@link fr.traqueur.structura.registries.PolymorphicRegistry#register(String, Class)} wins over it.</p>
 *
 * <pre>
 * &#64;Polymorphic(key = "type")
 * public sealed interface Storage extends Loadable permits Local, S3 {}
 *
 * public record Local(String path) implements Storage {}          // type: local
 * &#64;TypeName("s3") public record S3(String bucket) implements Storage {}   // type: s3
 * </pre>
 */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
public @interface TypeName {

    /**
     * {@return the name of the sub-type in the document}
     */
    String value();
}
