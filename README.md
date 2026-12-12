# Structura

[![Maven Central](https://img.shields.io/maven-central/v/dev.traqueur.structura/structura-core?label=Maven%20Central)](https://central.sonatype.com/namespace/dev.traqueur.structura)
[![CI](https://github.com/Traqueur-dev/Structura/actions/workflows/ci.yml/badge.svg)](https://github.com/Traqueur-dev/Structura/actions/workflows/ci.yml)
[![License: MIT](https://img.shields.io/badge/license-MIT-blue.svg)](LICENSE)
![Java 21+](https://img.shields.io/badge/Java-21%2B-orange)

**YAML configuration read into Java records, with errors that tell your users which line to fix.**

https://github.com/user-attachments/assets/588d803f-4e3a-46e4-869b-e10ddffc7fd2

```java
@Strict
public record Shop(String name, @Min(1) @Max(54) int maxItems, @Default("30m") Duration restock,
                   List<Offer> offers) implements Loadable {}

public record Offer(String item, @Min(1) int price) implements Loadable {}

Shop shop = Structura.load(Path.of("shop.yml"), Shop.class);
```

```yaml
name: Market
max-item: 54
offers:
  - item: diamond
    price: 120
```

```
shop.yml:2:1: unknown key 'max-item' (did you mean 'max-items'?)
```

Keys are the components in kebab-case, defaults and validation are annotations, and every error carries the
file, the line, the column and the path of the value. No getters, no setters, no mapper to configure.

https://github.com/user-attachments/assets/2dcaa298-9e4f-4838-9e81-c4cf4b6e0e40

## Installation

Structura is on Maven Central and needs Java 21. Its only dependency is SnakeYAML.

Gradle (Kotlin DSL):

```kotlin
dependencies {
    implementation("dev.traqueur.structura:structura-core:3.0.1")
    // Optional: write records back to YAML
    implementation("dev.traqueur.structura:structura-writer:3.0.1")
}
```

Gradle (Groovy DSL):

```groovy
dependencies {
    implementation 'dev.traqueur.structura:structura-core:3.0.1'
    implementation 'dev.traqueur.structura:structura-writer:3.0.1'
}
```

Maven:

```xml
<dependency>
    <groupId>dev.traqueur.structura</groupId>
    <artifactId>structura-core</artifactId>
    <version>3.0.1</version>
</dependency>
<dependency>
    <groupId>dev.traqueur.structura</groupId>
    <artifactId>structura-writer</artifactId>
    <version>3.0.1</version>
</dependency>
```

A BOM, `dev.traqueur.structura:structura-bom`, aligns the versions of both. Upgrading from 2.x? See
[MIGRATING.md](MIGRATING.md). Writing a Minecraft plugin? See [docs/minecraft.md](docs/minecraft.md).

## Why not Jackson?

Jackson reads YAML well, and for data exchanged between programs it is the right tool. A configuration file is
different: a person edits it, makes typos and puts a word where a number goes. With Jackson you add Bean
Validation, a policy for unknown keys and a way to turn its exceptions into something a server owner can act on.
Structura is built for that one job: records only, defaults and validation in the declaration, unknown keys
with a suggestion, every error located in the file, and a writer that keeps the comments a person wrote.
[docs/vs-jackson.md](docs/vs-jackson.md) puts the same configuration side by side.

Every configuration type implements `Loadable`. It is deliberate: it marks what may come out of a file, so that
Structura never instantiates a class that was not written to be configuration, and the boundary between your
settings and the rest of your code stays visible.

## What it does

**Read**
- records, nested records, lists, sets and maps, with the keys in kebab-case (or the names you give);
- `String`, numbers, booleans, enums, `UUID`, `URI`, `Path`, `BigDecimal`, `BigInteger`, `LocalDate`,
  `LocalDateTime`, `Instant`, `Duration` (`30s`, `1h30m`) and `Optional<T>`, with no custom reader;
- defaults with `@Default("30s")` or the typed `@DefaultInt(27)`, `@DefaultString`...;
- flattening with `@Options(inline = true)`, a map's key as a field with `@Options(isKey = true)`;
- [configurable enums](docs/enums.md), whose constants are filled from a file;
- a default file shipped in your jar with the user's file layered on top.

→ [Records and keys](docs/records.md)

**Validate and report**
- `@Min`, `@Max`, `@Size`, `@Pattern`, `@NotEmpty`, nested records included;
- errors with file, line, column, path and a stable kind; all of them at once with `collectErrors(true)`;
- unknown keys as errors, with the closest known key suggested, with `@Strict` or `strictKeys(true)`.

→ [Validation and errors](docs/validation.md)

**Polymorphism**
- a `@Polymorphic` interface read as the sub-type its discriminator names, in five layouts;
- a sealed interface needs no registration: its sub-types come from `permits`.

→ [Polymorphism](docs/polymorphism.md)

**Write**
- records written back to YAML, in the form the reader reads;
- `saveDefault` writes a default file with each `@Description` as a comment;
- `update` rewrites a file a person wrote, keeping their comments, and documents the keys it adds.

→ [Writing YAML](docs/writer.md)

**Extend and tool**
- custom readers and writers for your own types (Adventure `Component`, `Material`...), global or per processor;
- `Reference<T>` to objects your application owns, by key;
- a schema of what a record reads, rendered as JSON Schema for editor autocompletion;
- Java modules that export the API only.

→ [Custom readers](docs/readers.md) · [References](docs/references.md) · [Schema](docs/schema.md) ·
[Java modules](docs/modules.md) · [API overview](docs/api.md)

## Known limits

- **YAML only**, read with SnakeYAML. No JSON, TOML or properties.
- **Records only**, plus configurable enums. Mutable beans are not read, by design.
- **Unquoted decimals go through a `double`** in SnakeYAML: `19.90` is read as `19.9`. Quote a `BigDecimal` to
  keep every digit; the writer does it for you.
- **Polymorphic sub-types are registered**, unless the interface is sealed.
- **Comments are kept by `update`** within SnakeYAML's limits: the comments of a removed key go with it, and
  the spaces before an end-of-line comment are reduced to one.
- In a **modular application**, a non-public record or a configurable enum needs its package opened to
  `fr.traqueur.structura`.

## Contributing

Issues and pull requests are welcome. `./gradlew build` runs the tests and checks the Javadoc. Work happens on
`feature/...` branches opened against `develop`; releases are merged into `main` and published from a tag.

## License

[MIT](LICENSE)
