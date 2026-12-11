/**
 * Structura: YAML configuration read into Java records, validated, and written back.
 *
 * <p>Structura reads your records by reflection. A record in an exported package with public components needs
 * nothing more; a record that is not public, or a configurable enum, whose fields Structura fills, needs its
 * package opened to Structura:</p>
 * <pre>
 * module my.plugin {
 *     requires fr.traqueur.structura;
 *     opens my.plugin.config to fr.traqueur.structura;
 * }
 * </pre>
 */
@SuppressWarnings("module") // the qualified export names the writer, which is not compiled with the core
module fr.traqueur.structura {
    requires org.yaml.snakeyaml;
    // For the deprecated Updater, removed in 3.0 with it
    requires java.logging;

    exports fr.traqueur.structura;
    exports fr.traqueur.structura.annotations;
    exports fr.traqueur.structura.annotations.defaults;
    exports fr.traqueur.structura.annotations.validation;
    exports fr.traqueur.structura.api;
    exports fr.traqueur.structura.exceptions;
    exports fr.traqueur.structura.readers;
    exports fr.traqueur.structura.references;
    exports fr.traqueur.structura.registries;
    exports fr.traqueur.structura.schema;
    exports fr.traqueur.structura.types;

    // The writer builds on the reader's machinery; nothing else may reach it
    exports fr.traqueur.structura.internal to fr.traqueur.structura.writer;

    uses fr.traqueur.structura.api.StructuraWriter;
}
