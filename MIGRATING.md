# Migrating to Structura 3.0

3.0 makes every breaking change at once: the API stops exposing Structura's internals, so that the next
releases can improve them without breaking your code again. Most applications only change imports.

If you use `Structura`, the annotations, `Loadable`, the registries and the writer through `Structura.write`,
`update` and `saveDefault`, only the writer imports below concern you.

## Imports

### `StructuraProcessor`

| Before | After |
|--------|-------|
| `fr.traqueur.structura.StructuraProcessor` | `fr.traqueur.structura.api.StructuraProcessor` |
| `new StructuraProcessor(validate, collect, strict, readers, polymorphics, nested)` | `Structura.builder().withValidation(validate).collectErrors(collect).strictKeys(strict).readers(readers).polymorphics(polymorphics).validateNested(nested).build()` |

Every option of the constructors has its builder method; an option left out keeps its default (validation on,
the others off, nested validation on).

### Writer (`structura-writer`)

The writer's packages are merged into `fr.traqueur.structura.writer`, the module name the jar already declared.

| Before | After |
|--------|-------|
| `fr.traqueur.structura.writers.YamlStructuraWriter` | `fr.traqueur.structura.writer.YamlStructuraWriter` |
| `fr.traqueur.structura.writers.registries.CustomWriterRegistry` | `fr.traqueur.structura.writer.CustomWriterRegistry` |
| `fr.traqueur.structura.writers.writer.Writer` | `fr.traqueur.structura.writer.Writer` |
| `fr.traqueur.structura.writers.writer.ContextualWriter` | `fr.traqueur.structura.writer.ContextualWriter` |
| `fr.traqueur.structura.writers.writer.WriteContext` | `fr.traqueur.structura.writer.WriteContext` |
| `fr.traqueur.structura.writers.exceptions.StructuraWriterException` | `fr.traqueur.structura.writer.StructuraWriterException` |

A search and replace of `fr.traqueur.structura.writers.` (with its subpackage) does it:
`writers.registries.`, `writers.writer.` and `writers.exceptions.` all become `writer.`, and `writers.`
becomes `writer.`.

### Tools built on the schema

| Before | After |
|--------|-------|
| `fr.traqueur.structura.mapping.Polymorphism` | `fr.traqueur.structura.schema.Polymorphism` |
| `fr.traqueur.structura.mapping.UnknownKeys` | `fr.traqueur.structura.schema.UnknownKeys` |
| `new SchemaBuilder(polymorphics, hasReader).describe(type)` | `Schema.describe(type, polymorphics, readers)` |

## Removed

- **`Updater`**: the update check was already gone in 2.11.2. Maven Central, Dependabot or Renovate tell you
  about new versions.

## SnakeYAML

Structura still reads YAML with SnakeYAML, but as a runtime dependency only: no SnakeYAML type is part of its
API. If your code imports `org.yaml.snakeyaml` and relied on Structura to bring it, declare it:

```kotlin
implementation("org.yaml:snakeyaml:2.6")
```

## Modular applications

The jars are now named modules, with the names they already declared (`fr.traqueur.structura`,
`fr.traqueur.structura.writer`), so `requires` clauses do not change. What changes:

- the internal packages are not exported, so code using them no longer compiles;
- a record that is not public, and a configurable enum, need their package opened to Structura:
  `opens my.plugin.config to fr.traqueur.structura;`.

On the classpath, nothing changes.

## Internals

These classes, deprecated in 2.12, are no longer part of the API. They live in
`fr.traqueur.structura.internal` and `fr.traqueur.structura.writer.internal`, may change in any release, and
are left out of the Javadoc:

- core: `RecordInstanceFactory`, `ValueConverter`, `ReadSession`, `YamlDocument`, `FieldMapper`, `Validator`,
  `SchemaBuilder` (now package-private: use `Schema.describe`);
- writer: `LoadableSerializer`, `DocumentUpdater`, `Overrides`, `DefaultInstanceFactory`.

| You used | Use instead |
|----------|-------------|
| `FieldMapper.keyOf(component)` | `Structura.keyOf(component)` |
| `ValueConverter`, `RecordInstanceFactory` | `Structura.parse` / `load`, or a `StructuraProcessor` |
| `Validator` | `Structura.builder().withValidation(true)` (on by default) |
| `LoadableSerializer.toYaml` | `Structura.write` |
| `DefaultInstanceFactory.createDefault` | `Structura.saveDefault` |

If one of them did something the API does not offer, please open an issue.
