package fr.traqueur.structura;

import fr.traqueur.structura.api.StructuraProcessor;
import fr.traqueur.structura.annotations.Polymorphic;
import fr.traqueur.structura.annotations.TypeName;
import fr.traqueur.structura.annotations.defaults.DefaultString;
import fr.traqueur.structura.api.Loadable;
import fr.traqueur.structura.api.Structura;
import fr.traqueur.structura.exceptions.StructuraException;
import fr.traqueur.structura.registries.PolymorphicRegistries;
import fr.traqueur.structura.registries.PolymorphicRegistry;
import fr.traqueur.structura.schema.Schema;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * A sealed polymorphic interface needs no registration: its sub-types come from its {@code permits} clause.
 */
@DisplayName("Sealed polymorphic interfaces")
class SealedPolymorphicTest {

    @Polymorphic(key = "type")
    public sealed interface Storage extends Loadable permits Local, S3, Remote {}

    public record Local(String path) implements Storage {}

    @TypeName("s3")
    public record S3(String bucket, @DefaultString("eu-west-1") String region) implements Storage {}

    /** A sealed sub-interface: its own sub-types are sub-types of Storage. */
    public sealed interface Remote extends Storage permits Ftp, Sftp {}

    public record Ftp(String host) implements Remote {}

    public record Sftp(String host, String key) implements Remote {}

    public record App(Storage storage, List<Storage> mirrors) implements Loadable {}

    @Polymorphic
    public sealed interface Shape extends Loadable permits Circle, Square {}

    public record Circle(double radius) implements Shape {}

    public record Square(double side) implements Shape {}

    public record Drawing(Shape shape) implements Loadable {}

    @Polymorphic
    public sealed interface Broken extends Loadable permits Open {}

    /** Its implementations cannot be listed. */
    public non-sealed interface Open extends Broken {}

    public record Holder(Broken broken) implements Loadable {}

    @Polymorphic
    public sealed interface Clash extends Loadable permits A.Item, B.Item {}

    public static final class A { public record Item(int a) implements Clash {} }

    public static final class B { public record Item(int b) implements Clash {} }

    public record Clashing(Clash clash) implements Loadable {}

    @Polymorphic
    public sealed interface Late extends Loadable permits Early, Other {}

    public record Early(String value) implements Late {}

    public record Other(String value) implements Late {}

    public record LateHolder(Late late) implements Loadable {}

    @Test
    @DisplayName("reads a sub-type without any registration")
    void readsWithoutRegistration() {
        App app = Structura.parse("""
                storage:
                  type: local
                  path: /data
                mirrors:
                  - type: s3
                    bucket: backups
                  - type: sftp
                    host: mirror.example.com
                    key: id_ed25519
                """, App.class);

        assertEquals(new Local("/data"), app.storage());
        assertEquals(new S3("backups", "eu-west-1"), app.mirrors().get(0));
        assertEquals(new Sftp("mirror.example.com", "id_ed25519"), app.mirrors().get(1));
    }

    @Test
    @DisplayName("names the sub-types by @TypeName or their simple name, sealed sub-interfaces included")
    void namesInPermitsOrder() {
        PolymorphicRegistry<Storage> registry = PolymorphicRegistry.get(Storage.class);
        assertEquals(List.of("local", "s3", "ftp", "sftp"), List.copyOf(registry.availableNames()));
    }

    @Test
    @DisplayName("an unknown name lists the sub-types found")
    void unknownName() {
        StructuraException error = assertThrows(StructuraException.class,
                () -> Structura.parse("shape: {type: triangle, side: 2}", Drawing.class));
        assertTrue(error.getMessage().contains("circle"), error.getMessage());
        assertTrue(error.getMessage().contains("square"), error.getMessage());
    }

    @Test
    @DisplayName("the schema offers the sub-types found")
    void schema() {
        Schema shape = Structura.schema(Drawing.class).properties().getFirst();
        assertEquals(List.of("circle", "square"), List.copyOf(shape.subtypes().keySet()));
    }

    @Test
    @DisplayName("a processor's own registry wins over the permits clause")
    void ownRegistryWins() {
        PolymorphicRegistries own = PolymorphicRegistries.create();
        own.register(Shape.class, r -> r.register("round", Circle.class));
        StructuraProcessor processor = Structura.builder().polymorphics(own).build();

        Drawing drawing = processor.parse("shape: {type: round, radius: 2}", Drawing.class);
        assertEquals(new Circle(2), drawing.shape());
        assertThrows(StructuraException.class,
                () -> processor.parse("shape: {type: square, side: 2}", Drawing.class));
    }

    @Test
    @DisplayName("a global registration made after a read still wins")
    void laterGlobalRegistrationWins() {
        assertEquals(new Early("x"), Structura.parse("late: {type: early, value: x}", LateHolder.class).late());

        PolymorphicRegistry.create(Late.class, r -> r.register("first", Early.class));
        try {
            assertEquals(new Early("y"), Structura.parse("late: {type: first, value: y}", LateHolder.class).late());
            assertThrows(StructuraException.class,
                    () -> Structura.parse("late: {type: early, value: z}", LateHolder.class));
        } finally {
            PolymorphicRegistries.global().unregister(Late.class);
        }
        assertEquals(new Other("w"), Structura.parse("late: {type: other, value: w}", LateHolder.class).late());
    }

    @Test
    @DisplayName("a non-sealed sub-interface asks for an explicit registration")
    void nonSealedSubInterface() {
        StructuraException error = assertThrows(StructuraException.class,
                () -> Structura.parse("broken: {type: open}", Holder.class));
        assertTrue(error.getMessage().contains("Open is a non-sealed sub-type of the sealed Broken"),
                error.getMessage());
    }

    @Test
    @DisplayName("two sub-types with the same name are refused")
    void clash() {
        StructuraException error = assertThrows(StructuraException.class,
                () -> Structura.parse("clash: {type: item, a: 1}", Clashing.class));
        assertTrue(error.getMessage().contains("'item' is already registered"), error.getMessage());
    }

    @Test
    @DisplayName("strict mode checks the keys of a sub-type found from permits")
    void strictKeys() {
        StructuraProcessor strict = Structura.builder().strictKeys(true).build();
        StructuraException error = assertThrows(StructuraException.class,
                () -> strict.parse("storage: {type: local, pth: /data}\nmirrors: []", App.class));
        assertTrue(error.getMessage().contains("did you mean 'path'?"), error.getMessage());
    }

    @Test
    @DisplayName("register(Class) uses @TypeName too")
    void registerUsesTypeName() {
        PolymorphicRegistries own = PolymorphicRegistries.create();
        own.register(Storage.class, r -> r.register(S3.class));
        assertEquals(List.of("s3"), List.copyOf(own.get(Storage.class).availableNames()));
    }

    @Test
    @DisplayName("an explicit name wins over @TypeName")
    void explicitNameWins() {
        PolymorphicRegistries own = PolymorphicRegistries.create();
        own.register(Storage.class, r -> r.register("amazon", S3.class));
        assertTrue(own.get(Storage.class).get("amazon").isPresent());
        assertTrue(own.get(Storage.class).get("s3").isEmpty());
    }
}
