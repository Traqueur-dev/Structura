package fr.traqueur.structura.writers.exceptions;

import fr.traqueur.structura.exceptions.StructuraException;

/** Thrown by the structura-writers module when serialization or instance creation fails. */
public class StructuraWriterException extends StructuraException {

    /**
     * Creates the exception.
     *
     * @param message what failed
     */
    public StructuraWriterException(String message) {
        super(message);
    }

    /**
     * Creates the exception with its cause.
     *
     * @param message what failed
     * @param cause the failure that caused it
     */
    public StructuraWriterException(String message, Throwable cause) {
        super(message, cause);
    }
}
