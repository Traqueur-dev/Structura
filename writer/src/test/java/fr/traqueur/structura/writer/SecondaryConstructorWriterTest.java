package fr.traqueur.structura.writer;

import fr.traqueur.structura.annotations.Options;
import fr.traqueur.structura.annotations.Polymorphic;
import fr.traqueur.structura.annotations.defaults.DefaultInt;
import fr.traqueur.structura.annotations.defaults.DefaultString;
import fr.traqueur.structura.api.Loadable;
import fr.traqueur.structura.api.Structura;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.yaml.snakeyaml.Yaml;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The writer follows the canonical constructor of a record, whatever other constructors it declares.
 * It is declared between two others, so that it is neither the first nor the last one.
 */
@DisplayName("Writer: records with secondary constructors")
class SecondaryConstructorWriterTest {

    public record Upgrade(@DefaultString("speed") String id,
                          @Options(name = "max_level") @DefaultInt(3) int maxLevel) implements Loadable {

        public Upgrade(String id) {
            this(id, 1);
        }

        public Upgrade {
        }

        public Upgrade(int maxLevel, String id) {
            this(id, maxLevel);
        }
    }

    @Polymorphic(useKey = true, inline = true)
    public sealed interface Effect extends Loadable permits Boost {}

    public record Boost(@Options(name = "boost_level") int level) implements Effect {

        public Boost() {
            this(1);
        }

        public Boost {
        }

        public Boost(String level) {
            this(Integer.parseInt(level));
        }
    }

    public record Item(Effect effect) implements Loadable {}

    @TempDir
    Path dir;

    @Test
    @DisplayName("saveDefault writes the default of every component")
    void saveDefault() throws Exception {
        Path file = dir.resolve("upgrade.yml");

        Structura.saveDefault(file, Upgrade.class);

        assertEquals(Map.of("id", "speed", "max_level", 3), new Yaml().load(Files.readString(file)));
    }

    @Test
    @DisplayName("write uses the keys of the components, which read back")
    void write() throws Exception {
        Path file = dir.resolve("upgrade.yml");
        Upgrade upgrade = new Upgrade("range", 5);

        Structura.write(file, upgrade);

        assertEquals(Map.of("id", "range", "max_level", 5), new Yaml().load(Files.readString(file)));
        assertEquals(upgrade, Structura.load(file, Upgrade.class));
    }

    @Test
    @DisplayName("A sub-type selected by its key is written in its short form")
    void keySelected() throws Exception {
        Path file = dir.resolve("item.yml");
        Item item = new Item(new Boost(4));

        Structura.write(file, item);

        assertEquals(Map.of("effect", Map.of("boost", 4)), new Yaml().load(Files.readString(file)));
        assertEquals(item, Structura.load(file, Item.class));
    }
}
