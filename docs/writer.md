# Writing YAML

The optional `structura-writer` module writes records back to YAML: whole files, default files documented with your descriptions, or updates of a file a person wrote, its comments kept.

Records are written back in the form the reader reads, so a file written by Structura reads back to the same record. Add the module to your dependencies (see [Installation](../README.md#installation)).

> If the `structura-writer` module is not on the classpath, calling these methods throws a `StructuraException` explaining how to add it. The core module stays write-free.

## Writing a record to a file

`Structura.write(Path, Loadable)` serializes any `Loadable` record to YAML and writes it to disk. Parent directories are created automatically, and the file is overwritten if it already exists.

```java
import fr.traqueur.structura.api.Structura;

AppConfig config = new AppConfig("MyApp", 9000, true, database);

Structura.write(Path.of("plugins/myplugin/config.yml"), config);
```

A typical round-trip — load, modify, save:

```java
AppConfig config = Structura.load(path, AppConfig.class);

// Records are immutable, so build an updated copy
AppConfig updated = new AppConfig(
    config.appName(),
    config.port(),
    true,                  // enable debug
    config.database()
);

Structura.write(path, updated);

// Save the current values of every enum constant
Structura.writeEnum(Path.of("database-types.yml"), DatabaseType.class);

```

## Generating default config files

`Structura.saveDefault(Path, Class)` builds an instance from a record's `@Default*` annotations (and zero-values for unannotated fields), then writes it. Perfect for generating a starter config on first run.

```java
// Generate config.yml from the defaults declared on AppConfig
if (!Files.exists(configFile)) {
    Structura.saveDefault(configFile, AppConfig.class);
}
```

## Descriptions become comments

`write()` and `saveDefault()` write the description of each key (`@Description` or `@Options(description)`)
as a comment above it, and the record's own `@Description` at the top of the file, so the file a server owner
opens documents itself:

```java
@Description("Settings of the shop")
public record Shop(
        @Description("Name shown in the menu") @DefaultString("Shop") String name,
        @Description("Items on one page") @DefaultInt(27) int pageSize,
        @Description("Where the shop is open") Hours hours
) implements Loadable {}
```

```yaml
# Settings of the shop

# Name shown in the menu
name: Shop

# Items on one page
page-size: 27

# Where the shop is open
hours:
  # Opening hour, 0-23
  open: 9
```

`writeEnum()` and `saveDefaultEnum()` document the fields of a configurable enum the same way; a `@Description`
on a constant is written above it.

`update()` and `writeOverrides()` document only the keys they add: a key already in the file keeps the comments
a person wrote, or none.

> **Note:** `saveDefault()` does not check whether the file already exists — guard it yourself as shown above. It also cannot pick a concrete type for **polymorphic** interface fields (there is no default implementation to choose). For configs containing polymorphic fields, build an explicit default instance and use `write()` instead:
>
> ```java
> StorageConfig defaultStorage = new StorageConfig(new LocalBackend("./data", 100));
> Structura.write(storageFile, defaultStorage);
> ```

For configurable enums, `Structura.saveDefaultEnum(Path, Class)` is the enum counterpart: it serializes every constant like `writeEnum()`, but fills any `null` field from its `@Default*` annotation first — producing a complete, editable default template.

```java
if (!Files.exists(databasesFile)) {
    Structura.saveDefaultEnum(databasesFile, DatabaseType.class);
}
```

## What the serializer handles

The writer is symmetric with the reader — it understands the same feature set:

- camelCase → kebab-case key conversion (and `@Options(name = "...")` overrides)
- `@Options(inline = true)` — flattens a sub-record's fields into the parent map
- `@Options(inline = true)` on a `Map` — catch-all map: entries are written at the parent level, the field name is dropped
- `@Options(optional = true)` — null fields are silently omitted (not written as `null`)
- `@Options(isKey = true)` — both simple (key becomes the map key) and complex (key sub-record flattened)
- `@Polymorphic` in all modes — standard, `inline = true`, fully inline, and `useKey = true`
- `LocalDate` / `LocalDateTime` / `Instant` — written as ISO-8601 strings
- `Duration` — written in the short form (`1h30m`, `250ms`), ISO-8601 when it has none
- `UUID`, `URI`, `Path` — their text; `BigDecimal`, `BigInteger` — plain numbers
- `Optional<T>` — its value; an empty one is not written
- `@Description` / `@Options(description)` — written as a comment above the key
- Enums — constant name converted to kebab-case
- `Reference<T>` — serialized back to its key string
- Lists, Sets, and Maps of any of the above

## Rewriting a file a person wrote

`Structura.write` produces a fresh file. To change a file a person edits — from an in-game editor, for
instance — use `update`, which keeps their comments, the order of their keys and the quoting of the values
that did not change:

```java
Structura.update(file, edited);
```

```yaml
# Limits per player
limits:
  per-day: 8 # resets at midnight      <- only the value changed
  # weekly cap
  per-week: 20
```

A key the configuration no longer has is removed (with its comments), a new key goes after the existing
ones. SnakeYAML reduces the spaces before an end-of-line comment to one.

## Writing only what differs from the default

A server file read over a default shipped in the jar ([layered sources](records.md#layered-sources-defaults--overrides))
only needs what the server changed. `writeOverrides` writes exactly that, keeping the comments already in the
file — reading the file over the default gives the configuration back:

```java
ShopSettings defaults = Structura.parse(List.of(Source.ofResource("/config.yml")), ShopSettings.class);
Structura.writeOverrides(dataFolder.resolve("config.yml"), edited, defaults);
```

Sections are compared key by key, lists and values as a whole — the same rules as layered reading. Keys are
written with the same names the reader reads (`Structura.keyOf`).

## Custom Writers

For types the serializer doesn't know natively (e.g. Adventure's `Component`), register a `Writer<T>` — the symmetric counterpart to a custom reader:

```java
import fr.traqueur.structura.writer.CustomWriterRegistry;

CustomWriterRegistry.getInstance().register(
    Component.class,
    component -> MiniMessage.miniMessage().serialize(component)
);
```

A `Writer<T>` converts a Java value to its YAML-serializable form (a String, Number, Map, List, etc.). Pair it with a matching `CustomReaderRegistry` entry to keep your custom type fully round-trippable.

A writer registered for a class or an interface also serves its subclasses and implementations — the value of
a `Component` field is an internal implementation of `Component`, and the closest registered type wins.

A **contextual writer** also knows the type declared for the value and its path, and hands the values it holds
back to Structura — the symmetric of a contextual reader. One writer for `Resolvable.class` serves every
`Resolvable<T>`:

```java
CustomWriterRegistry.getInstance().registerContextual(Resolvable.class, (resolvable, ctx) ->
        resolvable.isPlaceholder()
                ? resolvable.placeholder()                              // "%server_pvp%"
                : ctx.write(resolvable.value(), ctx.typeArgument(0)));  // Team record, enum, list... by Structura's rules
// ctx.target() → Resolvable<Team>, ctx.path() → "rules.owner"
```

A failing writer names the path of the value: `Writer failed for Resolvable at rules.owner: ...`.

A writer can have registries of its own, looked up before the global ones:

```java
CustomWriterRegistry writers = CustomWriterRegistry.create();
writers.register(Component.class, MiniMessage.miniMessage()::serialize);
StructuraWriter writer = YamlStructuraWriter.with(writers, polymorphicRegistries);
writer.update(file, config);
```
