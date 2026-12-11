package fr.traqueur.structura.writers;

import fr.traqueur.structura.annotations.Polymorphic;
import fr.traqueur.structura.annotations.TypeName;
import fr.traqueur.structura.api.Loadable;
import fr.traqueur.structura.api.Structura;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.yaml.snakeyaml.Yaml;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The writer names the sub-types of a sealed interface as the reader finds them, without registration.
 */
@DisplayName("Writer: sealed polymorphic interfaces")
class SealedWriterTest {

    @Polymorphic(key = "type")
    public sealed interface Storage extends Loadable permits Local, S3Bucket {}

    public record Local(String path) implements Storage {}

    @TypeName("s3")
    public record S3Bucket(String bucket) implements Storage {}

    public record App(Storage storage, List<Storage> mirrors) implements Loadable {}

    @TempDir
    Path dir;

    @Test
    @DisplayName("writes the discriminator found from permits and reads back")
    void roundTrip() throws Exception {
        App app = new App(new Local("/data"), List.of(new S3Bucket("backups")));
        Path file = dir.resolve("app.yml");

        Structura.write(file, app);

        Map<String, Object> written = new Yaml().load(Files.readString(file));
        assertEquals(Map.of("type", "local", "path", "/data"), written.get("storage"));
        assertEquals(List.of(Map.of("type", "s3", "bucket", "backups")), written.get("mirrors"));
        assertEquals(app, Structura.load(file, App.class));
    }
}
