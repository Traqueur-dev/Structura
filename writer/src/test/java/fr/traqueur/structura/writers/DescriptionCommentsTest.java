package fr.traqueur.structura.writers;

import fr.traqueur.structura.annotations.Description;
import fr.traqueur.structura.annotations.Options;
import fr.traqueur.structura.annotations.Polymorphic;
import fr.traqueur.structura.annotations.defaults.DefaultInt;
import fr.traqueur.structura.annotations.defaults.DefaultString;
import fr.traqueur.structura.api.Loadable;
import fr.traqueur.structura.api.Structura;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The writer writes descriptions as comments above their keys.
 */
@DisplayName("Writer: descriptions as comments")
class DescriptionCommentsTest {

    @Description("Settings of the shop")
    public record Shop(
            @Description("Name shown in the menu") @DefaultString("Shop") String name,
            @Options(description = "Items on one page") @DefaultInt(27) int pageSize,
            String currency,
            @Description("Where the shop is open") Hours hours,
            @Description("Items for sale") List<Item> items,
            @Description("Rewards by name") Map<String, Reward> rewards
    ) implements Loadable {}

    public record Hours(@Description("Opening hour, 0-23") @DefaultInt(9) int open,
                        @Description("Closing hour, 0-23\nAfter midnight is not supported") @DefaultInt(18) int close)
            implements Loadable {}

    public record Item(@Description("The item's id") String id, int price) implements Loadable {}

    @Polymorphic(key = "type")
    public sealed interface Reward extends Loadable permits Money, Kit {}

    public record Money(@Description("Amount paid") int amount) implements Reward {}

    public record Kit(@Description("Kit to give") String kit) implements Reward {}

    @TempDir
    Path dir;

    private Shop shop() {
        return new Shop("Shop", 27, "gold", new Hours(9, 18), List.of(new Item("apple", 3)),
                Map.of("daily", new Money(10)));
    }

    @Test
    @DisplayName("write puts each description above its key, nested and polymorphic included")
    void write() throws Exception {
        Path file = dir.resolve("shop.yml");

        Structura.write(file, shop());

        assertEquals("""
                # Settings of the shop

                # Name shown in the menu
                name: Shop

                # Items on one page
                page-size: 27
                currency: gold

                # Where the shop is open
                hours:
                  # Opening hour, 0-23
                  open: 9
                  # Closing hour, 0-23
                  # After midnight is not supported
                  close: 18

                # Items for sale
                items:
                - # The item's id
                  id: apple
                  price: 3

                # Rewards by name
                rewards:
                  daily:
                    type: money
                    # Amount paid
                    amount: 10
                """, Files.readString(file));
        assertEquals(shop(), Structura.load(file, Shop.class));
    }

    public record Small(@Description("Name shown in the menu") @DefaultString("Shop") String name,
                        @Description("Items on one page") @DefaultInt(27) int pageSize) implements Loadable {}

    @Polymorphic(key = "kind", inline = true)
    public sealed interface Backend extends Loadable permits Mysql, Memory {}

    public record Mysql(@Description("Database host") String host) implements Backend {}

    public record Memory(int size) implements Backend {}

    public record Storage(@Description("The storage backend") Backend backend) implements Loadable {}

    @Test
    @DisplayName("saveDefault documents the file it creates")
    void saveDefault() throws Exception {
        Path file = dir.resolve("small.yml");

        Structura.saveDefault(file, Small.class);

        assertEquals("""
                # Name shown in the menu
                name: Shop

                # Items on one page
                page-size: 27
                """, Files.readString(file));
    }

    @Test
    @DisplayName("update documents a new key only, and keeps what a person wrote")
    void update() throws Exception {
        Path file = dir.resolve("small.yml");
        Files.writeString(file, """
                # my own words
                name: Market
                """);

        Structura.update(file, new Small("Market", 27));
        String once = Files.readString(file);

        assertEquals("""
                # my own words
                name: Market

                # Items on one page
                page-size: 27
                """, once);

        Structura.update(file, new Small("Market", 27));
        assertEquals(once, Files.readString(file), "a second update adds nothing");
    }

    @Test
    @DisplayName("update of a file that does not exist yet writes it documented")
    void updateNewFile() throws Exception {
        Path file = dir.resolve("absent.yml");

        Structura.update(file, new Small("Shop", 27));

        assertTrue(Files.readString(file).startsWith("# Name shown in the menu\nname: Shop\n"),
                Files.readString(file));
    }

    @Test
    @DisplayName("a discriminator next to its value gets no invented comment")
    void parentDiscriminator() throws Exception {
        Path file = dir.resolve("storage.yml");

        Structura.write(file, new Storage(new Mysql("db.local")));

        String text = Files.readString(file);
        assertFalse(text.contains("The type of"), text);
        assertTrue(text.contains("# The storage backend\nbackend:\n  # Database host\n  host: db.local"), text);
        assertEquals(new Storage(new Mysql("db.local")), Structura.load(file, Storage.class));
    }

    @Test
    @DisplayName("a record without descriptions is written as before")
    void noDescription() throws Exception {
        Path file = dir.resolve("item.yml");

        Structura.write(file, new Item("apple", 3));

        assertEquals("id: apple\nprice: 3\n".replace("id: apple", "# The item's id\nid: apple"),
                Files.readString(file));
        Path plain = dir.resolve("memory.yml");
        Structura.write(plain, new Memory(4));
        assertEquals("size: 4\n", Files.readString(plain));
    }

    @Description("Databases the plugin can use")
    public enum Database implements Loadable {
        @Description("The default database")
        MYSQL(3306, null),
        POSTGRESQL(5432, null);

        @Description("Port it listens on")
        private int port;
        @Description("Host, localhost when absent")
        @DefaultString("localhost")
        private String host;

        Database(int port, String host) {
            this.port = port;
            this.host = host;
        }
    }

    @Test
    @DisplayName("writeEnum and saveDefaultEnum document constants and fields")
    void enums() throws Exception {
        Path file = dir.resolve("databases.yml");

        Structura.saveDefaultEnum(file, Database.class);

        assertEquals("""
                # Databases the plugin can use

                # The default database
                mysql:
                  # Port it listens on
                  port: 3306
                  # Host, localhost when absent
                  host: localhost
                postgresql:
                  # Port it listens on
                  port: 5432
                  # Host, localhost when absent
                  host: localhost
                """, Files.readString(file));

        Structura.writeEnum(file, Database.class);
        assertTrue(Files.readString(file).startsWith("# Databases the plugin can use\n\n# The default database\nmysql:\n"),
                Files.readString(file));
    }
}
