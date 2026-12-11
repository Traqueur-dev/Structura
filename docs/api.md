# API overview

A summary of the entry points. The Javadoc is the complete reference.

## Main API Class: `Structura`

```java
// Parse from string
<T extends Loadable> T parse(String yamlContent, Class<T> configClass)

// Load from file path
<T extends Loadable> T load(Path filePath, Class<T> configClass)

// Load from File object
<T extends Loadable> T load(File file, Class<T> configClass)

// Load from resources
<T extends Loadable> T loadFromResource(String resourcePath, Class<T> configClass)

// Parse enum configuration
<E extends Enum<E> & Loadable> void parseEnum(String yamlContent, Class<E> enumClass)

// Load enum from file
<E extends Enum<E> & Loadable> void loadEnum(Path filePath, Class<E> enumClass)

// Load enum from resources
<E extends Enum<E> & Loadable> void loadEnumFromResource(String resourcePath, Class<E> enumClass)

// --- Processor (Structura.builder()...build()) ---

// Name the source in error positions ("shop.yml:3:12: ...")
<T extends Loadable> T parse(String yamlContent, Class<T> configClass, String sourceName)

// The same reads as Structura, with this processor's settings
<T extends Loadable> T load(Path file, Class<T> configClass)
<T extends Loadable> T load(File file, Class<T> configClass)
<T extends Loadable> T loadFromResource(String resourcePath, Class<T> configClass)
<E extends Enum<E> & Loadable> void loadEnum(Path file, Class<E> enumClass)
<E extends Enum<E> & Loadable> void loadEnumFromResource(String resourcePath, Class<E> enumClass)

// Layers, the last one on top
<T extends Loadable> T parse(List<Source> sources, Class<T> configClass)

// --- Sources ---

Source.of(Path file)                              // shown under its path
Source.ofResource(String resourcePath)            // Structura's class path, shown as "config.yml (jar)"
Source.ofResource(Class<?> anchor, String path)   // the class path of your own class
Source.of(String name, String text)

// --- Writing (requires the structura-writer module) ---

// Serialize a record to YAML and write it (creates parent dirs, overwrites)
void write(Path file, Loadable config)

// Build a default instance from @Default* annotations and write it
<T extends Loadable> void saveDefault(Path file, Class<T> configClass)

// Serialize every constant of a configurable enum to YAML
<E extends Enum<E> & Loadable> void writeEnum(Path file, Class<E> enumClass)

// Serialize every enum constant, filling null fields from @Default* annotations
<E extends Enum<E> & Loadable> void saveDefaultEnum(Path file, Class<E> enumClass)
```

## Polymorphic Registry API

```java
// Create and configure a registry
PolymorphicRegistry.create(InterfaceClass.class, registry -> {
    registry.register("key", ImplementationClass.class);
    registry.register(AutoNamedClass.class); // Uses lowercased class name
});

// Retrieve an existing registry
PolymorphicRegistry<InterfaceClass> registry = PolymorphicRegistry.get(InterfaceClass.class);

// Check available implementations
Set<String> availableTypes = registry.availableNames();
Optional<Class<? extends InterfaceClass>> impl = registry.get("key");
```

## Custom Reader Registry API

```java
CustomReaderRegistry registry = CustomReaderRegistry.getInstance();

// Register with Class (for non-generic types)
<T> void register(Class<T> targetClass, Reader<T> reader)

// Register with TypeToken (for generic types)
<T> void register(TypeToken<T> typeToken, Reader<T> reader)

// Check if reader exists
boolean hasReader(Class<?> targetClass)
boolean hasReader(TypeToken<?> typeToken)

// Unregister
boolean unregister(Class<?> targetClass)
boolean unregister(TypeToken<?> typeToken)

// Utility
void clear()
int size()
```

## Custom Writer Registry API

> Provided by the `structura-writer` module.

```java
CustomWriterRegistry registry = CustomWriterRegistry.getInstance();

// Register a writer for a type
<T> void register(Class<T> type, Writer<T> writer)

// Check / remove
boolean hasWriter(Class<?> type)
boolean unregister(Class<?> type)

// Utility
void clear()
```

## TypeToken API

```java
// Create TypeToken for generic types (requires {})
TypeToken<List<String>> token = new TypeToken<List<String>>() {};

// Factory method from Class
TypeToken<String> token = TypeToken.of(String.class);

// Factory method from Type
Type type = ... // from reflection
TypeToken<?> token = TypeToken.of(type);

// Get type information
Type getType()
Class<? super T> getRawType()
```

## Annotations

### `@Polymorphic`
```java
@Polymorphic(
        key = "type",      // Default: "type" - discriminator field name
        inline = false,    // Default: false - discriminator inside field value
                          // Set to true to place discriminator at parent level
        useKey = false     // Default: false - when true, the discriminator value
                          // becomes the YAML key instead of a separate field;
                          // with inline = true, the sub-type is the registered key present
)
```

### `@Options`
```java
@Options(
        name = "custom-field-name",    // Override field name
        optional = true,               // Mark as optional
        isKey = true,                  // Use for key-based mapping
        inline = false                 // Default: false - flatten record fields to parent level;
                                       // on a Map, absorb every key no sibling claims
)
```

### Default Value Annotations
```java
@DefaultString("default value")
@DefaultInt(42)
@DefaultLong(1000L)
@DefaultDouble(3.14)
@DefaultBool(true)
@Default("30s")          // any type read from a single value: Duration, UUID, URI, BigDecimal, LocalDate, enum...
@DefaultEmpty            // an absent List, Set, Collection or Map is empty
```

A record can be generic: a component whose type is a type variable is read as its bound
(`record Menu<S extends Surface>(String id, @Options(inline = true) S surface)` reads `surface` as a `Surface`).
