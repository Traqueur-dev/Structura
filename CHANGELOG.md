# Changelog

All notable changes to Structura. Versions follow [semantic versioning](https://semver.org):
a minor version adds features without breaking existing code.

## 3.0.2 — Records with several constructors

A fix for records that declare more than one constructor. No change to the API: replace `3.0.1` with `3.0.2` in
your build.

### Fixed

- **A record with more than one constructor** is always read, described and written through its canonical
  constructor. Java gives the constructors of a class in no particular order, so such a record sometimes failed
  to load with `Unable to find parameter at index`, and loaded again after a restart.

## 3.0.1 — Enums with a body

A fix for configurable enums (enums that implement `Loadable`) and a page that documents them. No change to
the API: replace `3.0.0` with `3.0.1` in your build.

### Fixed

- **A configurable enum whose constants have a body** (`COINS { ... }`) is read, validated and written: its
  fields were left untouched without an error, and `writeEnum` wrote empty sections.
- A validation error on a field of a configurable enum names the field and points at its value
  (`3:10: Value must be at least 0 (member.homes)`), not at the constant.

### Documentation

- [docs/enums.md](docs/enums.md): configurable enums on one page — what the file must hold, the short form,
  errors, reloading, writing the file and the pitfalls.

## 3.0.0 — A public API, and nothing else

Structura 3.0 draws the line between what you use and how it works: the internals leave the API, the jars
become Java modules that export only the public packages, and SnakeYAML is no longer part of your compile
classpath. Most code only changes imports. 3.0 is the release with every breaking change at once;
[MIGRATING.md](MIGRATING.md) lists each of them.

### Added

- **Structura is made of Java modules**: `fr.traqueur.structura` and `fr.traqueur.structura.writer`, the names
  their jars already declared. They export the API packages only; the internals are reachable by the writer
  alone. The writer is provided to `Structura` as a service. A modular application opens the packages of its
  non-public records and of its configurable enums to `fr.traqueur.structura`; on the classpath nothing changes.
- **`StructuraProcessor` reads files and resources**: `load(Path)`, `load(File)`, `loadFromResource`, `loadEnum`
  and `loadEnumFromResource`, as `Structura` does, with the settings of the processor (strict keys, collected
  errors...). Until now a configured processor could only parse text.
- **`Source.ofResource(Class<?> anchor, String path)`** reads a resource through the class loader of one of your
  classes. A Minecraft plugin that loads Structura from `libraries` reads the default file of its own jar with
  `Source.ofResource(MyPlugin.class, "/config.yml")`.

### Changed

- **The internals leave the API.** The classes deprecated in 2.12 (`RecordInstanceFactory`, `ValueConverter`,
  `ReadSession`, `YamlDocument`, `FieldMapper`, `Validator`, and in the writer `LoadableSerializer`,
  `DocumentUpdater`, `Overrides`, `DefaultInstanceFactory`) move to `fr.traqueur.structura.internal` and
  `fr.traqueur.structura.writer.internal`, which the Javadoc leaves out. `SchemaBuilder` becomes
  package-private: `Schema.describe(type, polymorphics, readers)` replaces it.
- **The writer's packages are merged into `fr.traqueur.structura.writer`**, its module name:
  `writers.YamlStructuraWriter`, `writers.registries.CustomWriterRegistry`, `writers.writer.*` and
  `writers.exceptions.StructuraWriterException` all move there.
- `Polymorphism` and `UnknownKeys`, documented for tools, move from `mapping` to `schema`.
- **`StructuraProcessor` moves to `fr.traqueur.structura.api`**, next to `Structura`, and is final. Its
  constructors, deprecated in 2.12, are no longer public: `Structura.builder()` creates it.
- **SnakeYAML is a runtime dependency only.** No SnakeYAML type is part of Structura's API: your code no
  longer compiles against SnakeYAML through Structura. Declare it yourself if you use it directly.
- **A new README**: what Structura is, installation and the reasons to use it on one screen; the reference moves to
  [docs/](docs/README.md), one page per subject, with a new page for Minecraft plugins and the validation
  annotations documented. Every exported package has its own Javadoc overview.
- [docs/vs-jackson.md](docs/vs-jackson.md) reads the same configuration with Jackson and with Structura, and shows
  the messages both give for the same mistakes.

### Fixed

- `loadFromResource` decodes the resource as UTF-8 whatever the `file.encoding` of the JVM, as files already were.
- The build compiles the sources and writes the Javadoc as UTF-8 whatever the locale of the machine.

### Removed

- **`Updater`**, deprecated since 2.11.2, which no longer did anything Structura used.

## 2.12.0 — On Maven Central, with less to write

Structura moves to Maven Central under `dev.traqueur.structura` (see Changed: one line to update in your
build, no code change). This release removes boilerplate: sealed interfaces need no registration, the
common JDK types need no custom reader, `@Default` covers every type read from text, and the files the
writer produces document themselves.

### Added

#### Polymorphism

- **A sealed polymorphic interface needs no registration.** When no registry exists for a sealed
  `@Polymorphic` interface, its sub-types come from its `permits` clause, sealed sub-interfaces included.
  Reading, writing, the schema and strict mode all see them. A registry created explicitly, global or per
  processor, always wins, even when created after a first read. A non-sealed sub-interface, whose
  implementations cannot be listed, is reported with a message asking for an explicit registration.
- **`@TypeName`** names a sub-type in the document (`@TypeName("s3") record S3Bucket(...)`). It applies to the
  sub-types found from `permits` and to `PolymorphicRegistry.register(Class)`; a name passed to
  `register(String, Class)` wins over it. Without it, the name is the simple name in lowercase, as before.

#### Types

- **Common JDK types without a custom reader:** `UUID`, `URI`, `Path`, `BigDecimal`, `BigInteger` and
  `Instant`. Each wrong value says what was expected (`not-a-uuid is not a UUID`).
- **`Duration`**, written `30s`, `5m`, `1h30m`, `2d`, `250ms` or in ISO-8601 (`PT30S`). A bare number is
  refused, since its unit would be a guess. The writer uses the short form;
  `fr.traqueur.structura.types.DurationFormat` parses and formats it.
- **`Optional<T>` components.** An absent or null key gives `Optional.empty()`, never null, and is not
  required; a present one is read as `T`. The writer leaves an empty one out.
- The schema knows these types: `uuid`, `uri` and `date-time` formats in the JSON Schema, a pattern for
  durations.

#### Defaults

- **`@Default("...")`**, the default of any type read from a single value, written as in the document and
  read the same way: `@Default("30s") Duration`, `@Default("https://api.example.com") URI`,
  `@Default("19.90") BigDecimal`, `@Default("2026-01-01") LocalDate`, an enum, or a type with a custom reader
  of text. A text that does not fit the type is reported at the key. It works on record components and on
  configurable enum fields, in the schema (a number stays a number in the JSON Schema) and with
  `saveDefault()`.
- `saveDefault()` writes zero for a `BigDecimal`, a `BigInteger` and a `Duration` without a default annotation.

#### Writer

- **Descriptions are written as comments.** `write()` and `saveDefault()` put the description of each key
  (`@Description` or `@Options(description)`) in a comment above it, and the record's own description at the
  top of the file; nested sections, lists, maps and polymorphic sub-types included. `writeEnum()` and
  `saveDefaultEnum()` do the same for the fields of a configurable enum, and a `@Description` on a constant
  is written above it (and shown in the schema). `update()` and `writeOverrides()` document only the keys
  they add, and leave the comments of existing keys alone.
- The writer quotes a `BigDecimal` that a `double` would not give back exactly (`'19.90'`), so that it reads
  back digit for digit.

### Changed

- **Structura is on Maven Central, as `dev.traqueur.structura`.** Replace `fr.traqueur.structura` with
  `dev.traqueur.structura` in your dependencies and use `mavenCentral()`; the groupez repository is no longer
  needed. Artifact names (`structura-core`, `structura-writer`, `structura-bom`) and Java packages
  (`fr.traqueur.structura.*`) do not change, so no code changes. Versions up to 2.11.2 stay where they were.
- Releases are signed and published from version tags; snapshots are no longer published.

### Deprecated

These are warnings for 3.0, which moves the internals out of the API in one go. Nothing changes in 2.12.

- **The public constructors of `StructuraProcessor`**, for removal: use `Structura.builder()`, which names each
  option (`withValidation`, `collectErrors`, `strictKeys`, `validateNested`, `readers`, `polymorphics`) and
  covers every constructor. In 3.0 the class moves to `fr.traqueur.structura.api`.
- **The classes that become internal in 3.0**, for removal from the API: `RecordInstanceFactory`,
  `ValueConverter`, `ReadSession`, `YamlDocument`, `FieldMapper`, `Validator`, `SchemaBuilder`, and in the
  writer `LoadableSerializer`, `DocumentUpdater`, `Overrides` and `DefaultInstanceFactory`. They were public
  only because Structura's own packages needed them. Use `Structura` (`parse`, `load`, `schema`, `write`,
  `update`...) or `StructuraProcessor` instead; if you rely on one of them for something the API does not
  offer, please open an issue. `DefaultValueRegistry` stays public.

### Fixed

- **An unquoted date or timestamp is read.** `day: 2026-01-05`, which SnakeYAML turns into a
  `java.util.Date`, failed with `Mon Jan 05 ... is not a date`; it now gives a `LocalDate`, a `LocalDateTime`
  or an `Instant`, in UTC.

## 2.11.2 — A library that stays offline

### Changed

- **Loading Structura no longer makes a network request.** The first use of `Structura` called
  `api.github.com` synchronously, without a timeout, to check for a newer release: a startup blocked
  offline or behind a proxy, a request made on behalf of every application using the library, and a
  warning in its logs. The check is gone; Maven Central, Dependabot or Renovate tell you about new versions.
- **The jars declare a module name and their version.** `Automatic-Module-Name` is
  `fr.traqueur.structura` for the core and `fr.traqueur.structura.writer` for the writer, the names the
  modules will keep. `Implementation-Version` carries the version, which `Updater.getVersion()` now reads:
  the `structura.properties` resource is gone.

### Deprecated

- `Updater`, which nothing calls anymore. It will be removed in 3.0.0.

### Fixed

- Messages and Javadoc called the writer module `structura-writers`; it is `structura-writer`.
- The public API of the core and the writer is fully documented: the 88 Javadoc warnings are fixed, and a
  new one fails the build. The Javadoc of `CustomWriterRegistry#write(Object, Class)` was not attached to
  the method and now is.
- The `example` module builds again: it pinned a beta of the Shadow plugin that no longer resolves.

## 2.11.1 — An update check that reads versions

### Fixed

- **The update check no longer calls a newer version outdated.** It compared the local version with the
  latest GitHub release as strings: the release tag `v2.9.0` never equalled `2.9.0`, and a version
  published before its GitHub release (2.10.0, 2.11.0) was announced as "not up to date, the latest
  version is v2.9.0". Versions are now compared as numbers, the `v` of a tag is ignored, and only a
  strictly older version is reported.
- A failed check (no network, rate limit) no longer reports the framework as outdated.

| Case | 2.11.0 | 2.11.1 |
|------|--------|--------|
| Local `2.11.0`, latest release `v2.9.0` | `The framework is not up to date, the latest version is v2.9.0` | *nothing* |
| Local `2.9.0`, latest release `v2.9.0` | `The framework is not up to date, the latest version is v2.9.0` | *nothing* |
| Local `2.2.1`, latest release `v2.11.1` | warning | warning |
| GitHub unreachable | `... the latest version is null` | *nothing* |

## 2.11.0 — Collection components, thread-safe writer

### Added

- **A component declared as `Collection<T>` is read**, as a list in the order of the document. It used to fail
  with `Unsupported collection type: java.util.Collection`, so `@DefaultEmpty Collection<T>` only worked when
  its key was absent. `saveDefault` gives it an empty list.

### Fixed

- **The writer is safe to use from several threads.** The serializer shared one SnakeYAML `Yaml` instance,
  which is not thread-safe, while the global writer serves every `Structura.write`: concurrent writes failed
  with `Nodes must be provided` or produced a wrong file. Each dump now gets its own instance.

## 2.10.0 — Menus: the key present, empty defaults, generic records

### Added

- **`@Polymorphic(useKey = true, inline = true)`: the sub-type is the key present.** The validator used to
  refuse the combination; it now means that exactly one of the registered names is present in the section and
  selects the sub-type. A sub-type with a component named like the key reads the whole section
  (`tab: {choice: [chat], initial: chat}`); any other reads the value of the key — a section
  (`select: {tab: chat}`), or a single value read into its only component (`toggle: view.chat`). On an inline
  component the key sits next to the parent's keys; elsewhere (map value, list element, plain component) the
  value's own section holds it. Strict mode knows the registered names; the writer writes the key then the
  value; the schema offers exactly one of the keys (`Schema.Discriminator.PRESENT_KEY`).
- **`@DefaultEmpty`**: an absent `List`, `Set`, `Collection` or `Map` is an immutable empty value instead of
  `MISSING` (or `null` when optional). Followed by enum fields, the schema, `saveDefault` and `writeOverrides`.
- **Type variables read by their bound**: `record Menu<S extends Surface>(..., S surface)` reads, describes and
  writes `surface` as a `Surface`. `TypeToken.rawTypeOf(Type)` exposes the rule.
- `StructuraException#pointAtKey()`: an error positioned on its key rather than its value.
- `mapping.Polymorphism`: the four polymorphic forms, for tools.

### Changed

- Polymorphic registries keep their registration order (`availableNames()`, error messages).
- The message of an error pointing at a key (an unknown key, two keys set together) no longer repeats the
  path at its end: it already names the key and its section.

### Messages

| Case | 2.9.0 | 2.10.0 |
|------|-------|--------|
| `@Polymorphic(useKey = true, inline = true)` in use | `Invalid @Polymorphic configuration: 'inline' and 'useKey' cannot both be true in ...` | *read* |
| No registered key on a required component | — | `1:1: 'control' is required but not provided: set one of toggle, select, step (control)` |
| Two registered keys | — | `2:44: 'toggle' and 'select' cannot both be set under 'buttons[0]': a Control is one of toggle, select, step` |
| A single value for a sub-type with several components | — | `2:8: 'creak' cannot be read as a Sound, which reads name, volume: write a section under 'sound' (sound)` |
| `toogle:` in strict mode | — | `unknown key 'toogle' under 'buttons[0]' (did you mean 'toggle'?)` |
| An absent `@DefaultEmpty List<Body> body` | `'body' is required but not provided (body)` | *empty list* |
| `@DefaultEmpty String title` | — | `@DefaultEmpty on Misplaced.title: @DefaultEmpty applies to a List, Set, Collection or Map, not String (title)` |
| `record Menu<S extends Surface>(..., S surface)` | `Unsupported type: S` | *read as a Surface* |

## 2.9.0 — Writers on par with readers

### Fixed

- **A writer registered for an interface or a superclass is used** for the values whose runtime class is a
  subtype. Writers were looked up by the exact runtime class, so the documented
  `register(Component.class, ...)` missed Adventure's components, whose class is an internal implementation.
  The closest registered type wins.
- **Multi-word enum values written by Structura are read back**: the writer writes `DARK_RED` as `dark-red`,
  which the reader now accepts (along with `DARK_RED` and `dark_red`); the JSON Schema offers that form.

### Added (`structura-writer`)

- **`ContextualWriter<T>`** with a `WriteContext`: the declared `target()` type, the `path()` of the value,
  `write(value)` / `write(value, type)` to serialize inner values with Structura's rules, `typeArgument(i)`.
  `CustomWriterRegistry#registerContextual(Class, writer)`. Plain `Writer<T>` are unchanged.
- **Writer registries per instance**: `CustomWriterRegistry.create()` and
  `YamlStructuraWriter.with(writers, polymorphics)`; the global registries stay the fallback.

### Changed

- The global writer registry is thread-safe.
- A failing writer names the path of the value: `Writer failed for X at owner: ...`.

## 2.8.0 — Nested validation by default

### Changed — behaviour

- **Validation descends into nested records by default**: every record held by a list or a set, a map value
  or a polymorphic component is validated, at any depth, by the processor and by
  `Validator#validate(instance, path)`. A configuration with, say, `price: 0` on an offer of a
  `List<Offer>` whose `price` is `@Min(1)` was accepted until 2.7.0 and is now refused:

  ```
  5:12: Value must be at least 1 (offers[1].price)
  ```

  `Structura.builder().validateNested(false)` restores the previous behaviour.

## 2.7.0 — Nested validation and strict enums

### Added

- **`Structura.builder().validateNested(true)`** validates every record reached through a list or a set
  (`offers[2].price`), a map value (`currencies.gems.symbol`), a polymorphic component, at any depth, and the
  lists and maps of enum constants; each error has its path and line and is collected with `collectErrors`.
  Off by default: configurations accepted before stay accepted.
- **Strict enums.** With `strictKeys(true)` or `@Strict` on the enum, `parseEnum` reports a key that is no
  constant and a key of a constant that none of its fields reads.
- `UnknownKeys.error(...)` / `UnknownKeys.closestKey(...)`: the unknown-key error and its suggestion, public
  for tools.

### Fixed

- An enum field of a generic type (`List<Offer> offers`) is converted with its type arguments; it used to
  hold raw maps.

### Messages, before and after

| Case | 2.6.0 | 2.7.0 |
|------|-------|-------|
| `price: 0` on the second offer, `@Min(1)`, with `validateNested(true)` | *accepted* | `5:12: Value must be at least 1 (offers[1].price)` |
| Same, without the option | *accepted* | *accepted* |
| `gold-pluss:` in an enum file, strict | *ignored* | `7:1: unknown key 'gold-pluss' (did you mean 'gold-plus'?)` |
| `treshold: 10` under a constant, strict | *ignored* | `3:3: unknown key 'treshold' under 'bronze' (did you mean 'threshold'?)` |

## 2.6.0 — A writer that keeps the file as written

What the writer did in 2.5.0, checked against the three needs of an in-game editor:

| Need | 2.5.0 | 2.6.0 |
|------|-------|-------|
| Rewrite a file keeping its comments and the order of its keys | No: `write` rebuilt the file, comments lost, keys in declaration order | `Structura.update(file, config)` |
| Write only what differs from the jar default, like the server file | No: the whole record was written | `Structura.writeOverrides(file, config, defaults)` |
| Use the same key names as the reader | Yes (same `FieldMapper`) | Yes, now tested against `Structura.keyOf` and a strict read |

### Added (`structura-writer`)

- **`Structura.update(Path, Loadable)`** rewrites a file with new values while keeping comments, key
  order and the quoting of unchanged values; a removed key goes away, a new key goes after the others, list
  indentation follows the file. Creates the file if needed.
- **`Structura.writeOverrides(Path, Loadable config, Loadable defaults)`** writes only what differs from the
  defaults — sections key by key, lists and values as a whole, as layered reading merges them — keeping the
  comments already in the file.
- `StructuraWriter#update` and `#writeOverrides`, as default methods of the SPI.

### Limits

- The comments attached to a removed key go with it.
- SnakeYAML reduces the spaces before an end-of-line comment to one.
- `writeOverrides` cannot express that a key of a map present in the default was removed: layered
  reading merges maps key by key.

## 2.5.0 — Keys, schema and registries per processor

### Added

- **`Structura.keyOf(RecordComponent)`** and **`Structura.keyOf(Enum)`** return the exact key the reader
  uses. The rule is documented: a hyphen goes between a lowercase letter and the uppercase letter that
  follows it, then the name is lowercased — `httpURL` → `http-url`, `HTTPServer` → `httpserver`,
  `level2Cap` → `level2cap`.
- **`Structura.schema(Class)`** / `StructuraProcessor#schema(Class)` describe a record as a `Schema` tree
  (keys, shapes, required keys, defaults, descriptions, polymorphic sub-types, list elements, map values),
  and `Schema#toJsonSchema()` renders it for editors.
- **`@Description("...")`** and **`@Options(description = "...")`** describe a component for the schema.
- **Registries per processor.** `Structura.builder().readers(CustomReaderRegistry.create())` and
  `.polymorphics(PolymorphicRegistries.create())`; the global registries stay the default and the fallback.

### Changed

- The global polymorphic registries are now thread-safe.
- Telling a list of records written as a map from a single record now honours `@Options(name)`.

## 2.4.0 — Layers and readers that see the value

### Added

- **Layered sources.** `StructuraProcessor#parse(List<Source>, Class)` (and `Structura.parse(List<Source>, Class)`,
  `parseEnum(List<Source>, Class)`) reads a default and its overrides in one call, without rewriting any
  text. Sections merge key by key at every depth; a list or a value of an upper layer replaces the one below.
  Each error names the layer and the line in that layer; strict mode checks every layer.
  `Source.of(name, text)`, `Source.of(Path)`, `Source.ofResource(path)`.
- **Contextual readers.** `ContextualReader<T>` receives a `ReadContext`: `raw()` as YAML typed it, `text()`,
  the full `target()` type, `path()`, `convert(Type)` and `typeArgument(int)`.
  `CustomReaderRegistry#registerContextual(Class | TypeToken, reader)`.
- **Generic readers.** `CustomReaderRegistry#registerGeneric(Resolvable.class, reader)` serves every
  parameterization of a type; a reader for an exact type wins over it.

### Changed

- During a read, a plain `Reader<T>` also receives the text of a number or a boolean when the value does
  not already have the requested type, so `amount: 100` and `amount: "100"` reach the same reader.
  The registry's own `convert(...)` methods keep handing only strings to a reader.

### Messages, before and after

| Case | 2.3.0 | 2.4.0 |
|------|-------|-------|
| `amount: 100` with a reader registered for `Amount` | `1:9: Unsupported conversion from 100 to com.example.Amount (amount)` | *read by the reader* |
| A failing reader | `1:9: Failed to convert value 'lots' to type Amount using custom reader: For input string: "lots" (amount)` | *unchanged*, kind `READER` |
| Wrong value in the server's file, read over the jar default | *needed a text merge; the line pointed into the rewritten text* | `config.yml:3:12: 'many' is not a number (limits.per-day)` |
| Wrong value kept from the jar default | *same* | `config.yml (jar):4:13: 'lots' is not a number (limits.per-week)` |

## 2.3.0 — Errors that say where

### Added

- **Located errors.** Every error raised while reading a document carries the path of the key
  (`limits.per-day`, `offers[2].price`, `currencies.gems.symbol`), its line and column, the source it
  was read from, and a stable kind: `StructuraException#path()`, `#line()`, `#column()`, `#source()`,
  `#kind()`, `#detail()`. Kinds: `UNKNOWN_KEY`, `MISSING`, `WRONG_TYPE`, `INVALID`, `READER`, `SYNTAX`,
  and `OTHER` for errors raised outside of a document.
- **`StructuraProcessor#parse(String, Class, String sourceName)`** and `#parseEnum(..., sourceName)` name
  the source in the position; `Structura.load(...)` passes the file path.
- **Collected errors.** `Structura.builder().collectErrors(true)` carries on past an error and throws a
  `StructuraErrors` (extends `StructuraException`) whose `errors()` lists every error of the document,
  located and in the order of the text.
- **Strict keys.** `Structura.builder().strictKeys(true)`, or `@Strict` on a record, makes a key that no
  component reads an `UNKNOWN_KEY` error suggesting the closest known key.

### Messages, before and after

Measured on the same documents with 2.2.1 and 2.3.0.

| Case | 2.2.1 | 2.3.0 |
|------|-------|-------|
| Wrong type in a nested record | `Failed to parse YAML for class Shop` (cause: `For input string: "many"`) | `3:12: 'many' is not a number (limits.per-day)` |
| Wrong type in a list element | `Failed to parse YAML for class Shop` (cause: `For input string: "cheap"`) | `8:12: 'cheap' is not a number (offers[1].price)` |
| Missing key in a nested record | `per-day is required but not provided` | `3:3: 'per-day' is required but not provided (limits.per-day)` |
| Missing key in a map value | `symbol is required but not provided` | `6:5: 'symbol' is required but not provided (currencies.gems.symbol)` |
| Validation rule | `Value must be at least 1` | `3:12: Value must be at least 1 (limits.per-day)` |
| Unknown polymorphic type | `No registered type found for gold in polymorphic type Reward. Available types: money` | `5:9: No registered type found for gold in polymorphic type Reward. Available types: money (reward.type)` |
| Invalid YAML | `Failed to parse YAML for class Shop` (cause: `while parsing a flow sequence…`) | `4:1: invalid YAML: expected ',' or ']', but got <stream end>` |
| Typo in a key (`max-item: 54`) | *no error, the default applies* | *unchanged by default*; with `strictKeys(true)`: `2:1: unknown key 'max-item' (did you mean 'max-items'?)` |
| Any of the above through `Structura.load(path)` | *no file name* | `config.yml:3:12: …` |
| A record refusing its values in its compact constructor | `Failed to create instance of Range. Arguments: [5, 1]` (the reason only in the cause) | `2:3: Range refused its values: min must not exceed max (range)` |

### Compatibility

- Nothing changes for code that does not enable the new modes: valid documents are read into the same
  values, and the existing test suite passes unchanged. One malformed shape is now refused: a section or
  a list where a boolean is expected (2.2.1 silently read it as `false`) is a `WRONG_TYPE` error.
- Messages gain a position and a path; their text stays the same apart from the cases listed above.
  Code matching on `getMessage()` should move to `kind()` and `path()`.
- An error raised outside of a document (registry misuse, a direct call to `Validator`) keeps its plain
  message.
- A map read into `Map<K, V>` now keeps the order of the document (`LinkedHashMap`) and accepts an empty
  value (`key:`), which used to fail with an internal error.
