/**
 * The machinery behind the writer: turning records into YAML, merging into an existing file, building
 * default instances.
 *
 * <p>Not part of Structura's API: these classes may change in any release, without notice. Applications go
 * through {@code Structura.write}, {@code update}, {@code saveDefault} and
 * {@link fr.traqueur.structura.writer.YamlStructuraWriter#with}.</p>
 */
package fr.traqueur.structura.writer.internal;
