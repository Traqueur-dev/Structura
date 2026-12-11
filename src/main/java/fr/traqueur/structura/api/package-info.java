/**
 * The entry points: {@link fr.traqueur.structura.api.Structura} reads, writes and describes configurations,
 * {@link fr.traqueur.structura.api.StructuraProcessor} does the same with options and registries of its own, and
 * {@link fr.traqueur.structura.api.Loadable} marks the types that may be read from a file.
 *
 * <pre>
 * public record Shop(String name, &#64;DefaultInt(27) int pageSize) implements Loadable {}
 *
 * Shop shop = Structura.load(Path.of("shop.yml"), Shop.class);
 * </pre>
 */
package fr.traqueur.structura.api;
