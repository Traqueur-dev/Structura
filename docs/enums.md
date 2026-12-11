# Configurable enums

An enum that implements `Loadable` keeps its constants, which your code names, switches on and compares, and
takes the values of their fields from a file. Use one when the code knows the set of entries (ranks, rewards,
database kinds) and the file only tunes them. When the file decides which entries exist, read a
`Map<String, YourRecord>` instead.

## Declaring

```java
public enum Rank implements Loadable {
    MEMBER, VIP, ADMIN;

    @Description("Shown before the player's name")
    @DefaultString("") public String prefix;

    @Min(0) @DefaultInt(1) public int homes;

    @Options(optional = true) public List<String> permissions;
}
```

```yaml
# ranks.yml
member:
  prefix: "&7"
  homes: 1
vip:
  prefix: "&6[VIP] "
  homes: 5
  permissions: [shop.discount]
admin:
  prefix: "&c[Admin] "
  homes: 50
```

```java
Structura.loadEnum(dataFolder.resolve("ranks.yml"), Rank.class);

if (player.homeCount() >= Rank.VIP.homes) { ... }
```

- Every instance field of the enum is read; static fields are left alone. A field can be public or not.
- A constant is read from its name in kebab-case (`GOLD_PLUS` → `gold-plus`), a field from its name in
  kebab-case (`defaultPort` → `default-port`) or from `@Options(name = "...")`.
- A field reads every type a record component reads: numbers, durations, records, lists, maps, polymorphic
  interfaces, types with a custom reader. See [records.md](records.md#common-value-types).
- Constants with a body (`COINS { ... }`) are read like the others.

## Reading

```java
Structura.loadEnum(Path file, Class<E> enumClass)
Structura.loadEnum(File file, Class<E> enumClass)
Structura.loadEnumFromResource(String resourcePath, Class<E> enumClass)
Structura.parseEnum(String yaml, Class<E> enumClass)
Structura.parseEnum(List<Source> layers, Class<E> enumClass)   // a default in the jar, the server's file on top
```

A processor built with `Structura.builder()` has the same methods, with its settings (strict keys, all
errors at once, its own readers).

## What the file must hold

- **Every constant.** A constant missing from the file is an error, even when all its fields have defaults:
  `ranks.yml:1:1: Missing data for enum constant: admin (admin)`.
- **Not every field.** A field missing under its constant takes its `@Default*` value. Without a default, the
  field keeps the value it has: its Java initializer the first time, the value of the previous read after that
  (see [Reloading](#reloading)).
- `@Options(optional = true)` does not change the read. It marks the field as not required in the
  [JSON Schema](schema.md), and `writeEnum` leaves the key out when the field is `null`.

## Short form

A constant written as a single value instead of a section gives that value to its field. This suits an enum
with one field:

```java
public enum Color implements Loadable {
    RED, GREEN;
    public String hex;
}
```

```yaml
red: "#ff0000"
green: "#00ff00"
```

To accept both a short and a long form under the same constant, mark one field `@Options(inline = true)`:
see [Inline on an enum field](records.md#inline-on-an-enum-field).

## Errors

The validation annotations work on fields as on record components, and every error is located:

```
ranks.yml:3:10: Value must be at least 0 (member.homes)
ranks.yml:6:10: 'lots' is not a number (vip.homes)
```

With `collectErrors(true)` every constant is read and all the errors are reported at once. With
`strictKeys(true)`, or `@Strict` on the enum, a key that is no constant and a key that no field reads are
errors too:

```
ranks.yml:4:1: unknown key 'vipp' (did you mean 'vip'?)
ranks.yml:10:3: unknown key 'home' under 'admin' (did you mean 'homes'?)
```

When a read fails, the fields read before the error keep their new values: check the file before relying on
the constants, or read it again once it is fixed.

## Reloading

Reading the file again sets the fields of the same constants: code that holds `Rank.VIP` sees the new values.
A key removed from the file goes back to its `@Default*` value; a field without a default keeps the value of
the previous read. Give a default to every field that a server owner may remove.

The fields are plain fields, written in place. Read the file at startup or on the thread that uses the
constants, for example the main thread of a Minecraft server, rather than while other threads read them.

## Writing the file

With the `structura-writer` module:

```java
Structura.writeEnum(file, Rank.class);        // the current values of every constant
Structura.saveDefaultEnum(file, Rank.class);  // the same, null fields filled from their @Default* annotations
```

A `@Description` on a field or on a constant is written as a comment above it. See [writer.md](writer.md).

## Pitfalls

- **A `final` field initialized with a constant** (`public final int homes = 3;`) is inlined by the
  compiler: the read sets the field, but the code keeps seeing `3`. Leave out `final` on the fields the
  file sets.
- **Java modules**: Structura sets the fields by reflection, so the package of the enum must be opened
  to `fr.traqueur.structura` (`opens com.example.config to fr.traqueur.structura;`). See [modules.md](modules.md).
