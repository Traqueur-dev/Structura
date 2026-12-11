package fr.traqueur.structura.writers.writer;

import fr.traqueur.structura.writers.exceptions.StructuraWriterException;

/**
 * Converts a Java value to its YAML-serializable form.
 * Symmetric counterpart to {@link fr.traqueur.structura.readers.Reader}.
 *
 * @param <T> the Java type to serialize
 */
@FunctionalInterface
public interface Writer<T> {

    /**
     * Converts a value to a form SnakeYAML can write: a scalar, a {@code List} or a {@code Map}.
     *
     * @param value the value to write
     * @return its YAML-serializable form
     * @throws StructuraWriterException if the value cannot be written
     */
    Object write(T value) throws StructuraWriterException;
}
