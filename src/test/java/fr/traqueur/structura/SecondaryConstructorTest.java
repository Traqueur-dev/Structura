package fr.traqueur.structura;

import fr.traqueur.structura.annotations.Options;
import fr.traqueur.structura.annotations.defaults.DefaultInt;
import fr.traqueur.structura.api.Loadable;
import fr.traqueur.structura.api.Structura;
import fr.traqueur.structura.internal.FieldMapper;
import fr.traqueur.structura.schema.Schema;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/**
 * A record is read through its canonical constructor, whatever other constructors it declares.
 * The canonical constructor is declared between two others, so that it is neither the first nor the
 * last one: the JVM gives the constructors of a class in no particular order.
 */
@DisplayName("Records with secondary constructors")
class SecondaryConstructorTest {

    public record Upgrade(String id, @Options(name = "max_level") @DefaultInt(3) int maxLevel,
                          @Options(optional = true) String permission) implements Loadable {

        public Upgrade(String id) {
            this(id, 1, null);
        }

        public Upgrade {
        }

        public Upgrade(int maxLevel, String id, String permission) {
            this(id, maxLevel, permission);
        }
    }

    public record Keyed(@Options(isKey = true) Upgrade upgrade, int price) implements Loadable {}

    @Test
    @DisplayName("Every component is read, with the annotations of the canonical constructor")
    void reads() {
        assertEquals(new Upgrade("speed", 5, "bees.speed"),
                Structura.parse("id: speed\nmax_level: 5\npermission: bees.speed", Upgrade.class));
        assertEquals(new Upgrade("speed", 3, null), Structura.parse("id: speed", Upgrade.class));
    }

    @Test
    @DisplayName("A complex key finds the keys of its record")
    void complexKey() {
        assertEquals(Set.of("id", "max_level", "permission"), new FieldMapper().getRecordFieldNames(Upgrade.class));
        assertEquals(new Keyed(new Upgrade("speed", 5, null), 10),
                Structura.parse("id: speed\nmax_level: 5\nprice: 10", Keyed.class));
    }

    @Test
    @DisplayName("The schema describes the components")
    void schema() {
        List<Schema> properties = Structura.schema(Upgrade.class).properties();

        assertEquals(List.of("id", "max_level", "permission"), properties.stream().map(Schema::key).toList());
        assertEquals(List.of(true, false, false), properties.stream().map(Schema::required).toList());
    }

    @Test
    @DisplayName("The canonical constructor is the one with the types of the components")
    void canonicalConstructor() {
        assertArrayEquals(new Class<?>[]{String.class, int.class, String.class},
                FieldMapper.canonicalConstructor(Upgrade.class).getParameterTypes());
    }
}
