# Minecraft plugins

Structura was born for Paper and Spigot plugins: configuration files edited by server owners who are not Java
developers, and who deserve an error that says which line to fix.

## Getting Structura on the server

### From Maven Central, with `libraries`

Spigot and Paper download the libraries listed in `plugin.yml` from Maven Central when the plugin loads, so
Structura does not have to be in your jar:

```yaml
libraries:
  - dev.traqueur.structura:structura-core:3.0.0
  - dev.traqueur.structura:structura-writer:3.0.0
```

Declare the same artifacts as `compileOnly` in your build. Structura is then loaded by the library class loader,
which does not see your plugin's jar: read the default file of your jar with
`Source.ofResource(MyPlugin.class, "/config.yml")`, which goes through your plugin's class loader (see below).

### Shaded into the plugin

With the Shadow plugin, include Structura in your jar and relocate SnakeYAML, so that your plugin does not
depend on the version the server ships:

```kotlin
dependencies {
    implementation("dev.traqueur.structura:structura-core:3.0.0")
    implementation("dev.traqueur.structura:structura-writer:3.0.0")
}

tasks.shadowJar {
    relocate("org.yaml.snakeyaml", "my.plugin.libs.snakeyaml")
    relocate("fr.traqueur.structura", "my.plugin.libs.structura")
    // The writer is found through META-INF/services: keep the service files, relocated with the classes
    mergeServiceFiles()
}
```

Without `mergeServiceFiles()`, `Structura.write` cannot find the writer once relocated.

## A plugin's configuration

```java
@Description("Settings of the shop")
public record ShopSettings(
        @Description("Items on one page") @Min(1) @Max(54) @DefaultInt(27) int pageSize,
        @Description("How often the stock refills") @Default("30m") Duration restock,
        @Description("Message shown when the shop opens") @Default("<green>Welcome!") Component welcome,
        List<Offer> offers
) implements Loadable {}

public record Offer(Material item, @Min(1) int price) implements Loadable {}
```

```java
public final class ShopPlugin extends JavaPlugin {

    private ShopSettings settings;

    @Override
    public void onEnable() {
        CustomReaderRegistry.getInstance().register(Component.class, MiniMessage.miniMessage()::deserialize);
        CustomReaderRegistry.getInstance().register(Material.class, Material::matchMaterial);
        reload();
    }

    public void reload() {
        Path file = getDataFolder().toPath().resolve("config.yml");
        if (Files.notExists(file)) {
            Structura.saveDefault(file, ShopSettings.class);   // documented with the @Description texts
        }
        try {
            settings = Structura.load(file, ShopSettings.class);
        } catch (StructuraException e) {
            // config.yml:4:13: 'many' is not a number (page-size)
            getLogger().severe(e.getMessage());
        }
    }
}
```

The default file written by `saveDefault` carries every description as a comment:

```yaml
# Settings of the shop

# Items on one page
page-size: 27

# How often the stock refills
restock: 30m
...
```

## Defaults shipped in the jar

To keep the full default file in your jar and let the server's file override only what it changes, read both
as layers. Read the jar's file through a class of your plugin, whose class loader sees it:

```java
ShopSettings settings = Structura.parse(List.of(
        Source.ofResource(ShopPlugin.class, "/config.yml"),
        Source.of(getDataFolder().toPath().resolve("config.yml"))
), ShopSettings.class);
```

An error names the layer it comes from (`config.yml (jar):4:13: ...`). This works whether Structura is shaded
into your jar or loaded from `libraries`; `Source.ofResource("/config.yml")`, which reads through Structura's
own class loader, finds the file only when Structura is shaded.

## Adding the keys of a new version

When an update adds keys, `Structura.update` writes them into the server's file, documented, and leaves
everything the owner wrote, comments included:

```java
Structura.update(file, settings);
```

`Structura.writeOverrides(file, settings, defaults)` writes only the values that differ from the defaults.

## Typos

Server owners make typos. Strict mode turns an unknown key into an error with the closest known key, instead
of silently applying the default:

```java
@Strict
public record ShopSettings(...) implements Loadable {}
```

```
config.yml:2:1: unknown key 'page-sise' (did you mean 'page-size'?)
```

With `Structura.builder().collectErrors(true).build()`, the whole file is reported at once.
