package fr.traqueur.structura;

import fr.traqueur.structura.api.Loadable;
import fr.traqueur.structura.api.Source;
import fr.traqueur.structura.api.Structura;
import fr.traqueur.structura.api.StructuraProcessor;
import fr.traqueur.structura.exceptions.StructuraException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("StructuraProcessor load methods")
class ProcessorLoadTest {

    public record Shop(String name, int slots) implements Loadable {}

    public enum Rank implements Loadable {
        MEMBER, ADMIN;
        public String prefix;
    }

    private final StructuraProcessor processor = Structura.builder().strictKeys(true).build();

    @Test
    @DisplayName("load(Path) reads the file as UTF-8 and names it in errors")
    void loadPath(@TempDir Path dir) throws Exception {
        Path file = dir.resolve("shop.yml");
        Files.writeString(file, "name: \"Café\"\nslots: 9\n", StandardCharsets.UTF_8);
        assertEquals(new Shop("Café", 9), processor.load(file, Shop.class));
        assertEquals(new Shop("Café", 9), processor.load(file.toFile(), Shop.class));

        Files.writeString(file, "name: a\nslot: 9\n");
        StructuraException error = assertThrows(StructuraException.class, () -> processor.load(file, Shop.class));
        assertTrue(error.getMessage().startsWith(file + ":2:1:"), error.getMessage());
    }

    @Test
    @DisplayName("load of a missing file names its absolute path")
    void missingFile(@TempDir Path dir) {
        Path file = dir.resolve("absent.yml");
        StructuraException error = assertThrows(StructuraException.class, () -> processor.load(file, Shop.class));
        assertTrue(error.getMessage().contains("Unable to read file: " + file.toAbsolutePath()), error.getMessage());
    }

    @Test
    @DisplayName("loadFromResource reads UTF-8 whatever the platform charset")
    void loadResource() {
        assertEquals(new Shop("Café Œuvre", 9),
                processor.loadFromResource("/fr/traqueur/structura/processor-load.yml", Shop.class));
        StructuraException error = assertThrows(StructuraException.class,
                () -> processor.loadFromResource("/absent.yml", Shop.class));
        assertTrue(error.getMessage().contains("Resource not found: /absent.yml"));
    }

    @Test
    @DisplayName("loadEnum fills the constants from a file")
    void loadEnum(@TempDir Path dir) throws Exception {
        Path file = dir.resolve("ranks.yml");
        Files.writeString(file, "member:\n  prefix: \"[M]\"\nadmin:\n  prefix: \"[A]\"\n");
        processor.loadEnum(file, Rank.class);
        assertEquals("[M]", Rank.MEMBER.prefix);
        assertEquals("[A]", Rank.ADMIN.prefix);
    }

    @Test
    @DisplayName("Source.ofResource(Class, path) reads through the anchor's class loader")
    void sourceOfResourceWithAnchor() {
        Source source = Source.ofResource(ProcessorLoadTest.class, "/fr/traqueur/structura/processor-load.yml");
        assertEquals("fr/traqueur/structura/processor-load.yml (jar)", source.name());
        assertEquals(new Shop("Café Œuvre", 9), processor.parse(List.of(source), Shop.class));

        Source relative = Source.ofResource(ProcessorLoadTest.class, "processor-load.yml");
        assertEquals("processor-load.yml (jar)", relative.name());
        assertEquals(source.text(), relative.text());
    }
}
