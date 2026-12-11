# Java modules (JPMS)

Structura and its writer are named modules, `fr.traqueur.structura` and `fr.traqueur.structura.writer`; on the
classpath nothing changes. In a modular application, require the module you use (the writer requires the core
transitively):

```java
module my.plugin {
    requires fr.traqueur.structura.writer;
    opens my.plugin.config to fr.traqueur.structura;
}
```

Structura reads your records by reflection. A public record in an exported package needs nothing more; a record
that is not public, or a configurable enum, whose fields Structura fills, needs its package opened to
`fr.traqueur.structura` as above. Without it the read fails with
`module my.plugin does not "opens my.plugin.config" to module fr.traqueur.structura`.

Only the API packages are exported: `fr.traqueur.structura.internal` and `fr.traqueur.structura.writer.internal`
cannot be reached.
