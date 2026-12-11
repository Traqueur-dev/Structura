package fr.traqueur.structura.api;

import fr.traqueur.structura.exceptions.StructuraException;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Objects;

/**
 * A YAML text and the name it is shown under in error positions, read as one layer of a document.
 *
 * <pre>
 * ShopSettings settings = processor.parse(List.of(
 *         Source.ofResource("/config.yml"),          // the default shipped in the jar
 *         Source.of(dataFolder.resolve("config.yml")) // the server's file, on top
 * ), ShopSettings.class);
 * </pre>
 *
 * @param name the name shown in error positions, such as {@code config.yml (jar)}
 * @param text the YAML content; may be empty, an empty layer changes nothing
 */
public record Source(String name, String text) {

    /**
     * Creates a source, checking that its name and text are present.
     *
     * @param name the name shown in error positions
     * @param text the YAML content
     */
    public Source {
        Objects.requireNonNull(name, "name cannot be null");
        Objects.requireNonNull(text, "text cannot be null");
    }

    /**
     * Creates a source.
     *
     * @param name the name shown in error positions, such as {@code config.yml (jar)}
     * @param text the YAML content
     * @return the source
     */
    public static Source of(String name, String text) {
        return new Source(name, text);
    }

    /**
     * Reads a file, shown under its path as given.
     *
     * @param file the file
     * @return the source
     * @throws StructuraException if the file cannot be read
     */
    public static Source of(Path file) {
        try {
            return new Source(file.toString(), Files.readString(file));
        } catch (IOException e) {
            throw new StructuraException("Unable to read file: " + file.toAbsolutePath(), e);
        }
    }

    /**
     * Reads a resource of Structura's class path, shown as {@code path (jar)}. When Structura is loaded by
     * another class loader than your code (a Minecraft plugin's {@code libraries}, an application server),
     * use {@link #ofResource(Class, String)}, which reads through your own class.
     *
     * @param resourcePath the resource path, such as {@code /config.yml}
     * @return the source
     * @throws StructuraException if the resource cannot be found or read
     */
    public static Source ofResource(String resourcePath) {
        return ofResource(Source.class, resourcePath);
    }

    /**
     * Reads a resource through the class loader of {@code anchor}, shown as {@code path (jar)}:
     * {@code Source.ofResource(MyPlugin.class, "/config.yml")} finds the file of your jar whichever class
     * loader loaded Structura. A path without a leading {@code /} is relative to the package of {@code anchor},
     * as with {@link Class#getResourceAsStream(String)}.
     *
     * @param anchor       a class of the jar that holds the resource
     * @param resourcePath the resource path, such as {@code /config.yml}
     * @return the source
     * @throws StructuraException if the resource cannot be found or read
     */
    public static Source ofResource(Class<?> anchor, String resourcePath) {
        String name = resourcePath.startsWith("/") ? resourcePath.substring(1) : resourcePath;
        return new Source(name + " (jar)", readResource(anchor, resourcePath));
    }

    /**
     * Reads a resource as UTF-8 text.
     *
     * @param anchor       the class whose class loader finds the resource
     * @param resourcePath the resource path
     * @return its text
     * @throws StructuraException if the resource cannot be found or read
     */
    static String readResource(Class<?> anchor, String resourcePath) {
        Objects.requireNonNull(anchor, "anchor cannot be null");
        Objects.requireNonNull(resourcePath, "resourcePath cannot be null");
        try (InputStream stream = anchor.getResourceAsStream(resourcePath)) {
            if (stream == null) {
                throw new StructuraException("Resource not found: " + resourcePath);
            }
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new StructuraException("Unable to read resource: " + resourcePath, e);
        }
    }
}
