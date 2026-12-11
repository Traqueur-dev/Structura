# Structura documentation

- [Records and keys](records.md): key names, defaults, optional keys, flattening, key mapping, collections, value
  types, layered sources
- [Configurable enums](enums.md): constants filled from a file, what the file must hold, reloading
- [Validation and errors](validation.md): validation annotations, located errors, all errors at once, strict keys
- [Polymorphism](polymorphism.md): `@Polymorphic` interfaces, sealed interfaces, the five layouts
- [Custom readers](readers.md): your own types, generic types, registries per processor
- [References](references.md): `Reference<T>` to objects your application owns
- [Writing YAML](writer.md): `write`, `saveDefault`, `update`, `writeOverrides`, comments, custom writers
- [Schema](schema.md): what a record reads, JSON Schema for editors
- [Java modules](modules.md): using Structura in a modular application
- [Minecraft plugins](minecraft.md): getting Structura on a server, a plugin's configuration, reloads
- [API overview](api.md): the entry points at a glance
- [Structura and Jackson](vs-jackson.md): the same configuration with both

The [Javadoc](https://javadoc.io/doc/dev.traqueur.structura/structura-core) is the complete reference;
[MIGRATING.md](../MIGRATING.md) lists the changes of 3.0.
