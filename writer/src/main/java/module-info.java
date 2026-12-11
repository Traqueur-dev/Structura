/**
 * The writer of Structura: records written back to YAML, existing files updated with their comments kept,
 * default files generated with their descriptions as comments. Found by {@code Structura} through
 * {@link java.util.ServiceLoader} when this module is present.
 */
module fr.traqueur.structura.writer {
    requires transitive fr.traqueur.structura;
    requires org.yaml.snakeyaml;

    exports fr.traqueur.structura.writer;

    provides fr.traqueur.structura.api.StructuraWriter with fr.traqueur.structura.writer.YamlStructuraWriter;
}
