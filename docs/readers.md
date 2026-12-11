# Custom readers

Teach Structura a type it does not know (an Adventure `Component`, a `Material`, your own value types), globally or per processor.

**NEW!** Structura supports custom type readers for external libraries and complex custom types. This is perfect for integrating with third-party libraries like Adventure API, or implementing custom deserialization logic.

## Basic Custom Readers

For simple types, register a reader using the class:

```java
import fr.traqueur.structura.registries.CustomReaderRegistry;

// Example with Adventure API Component
CustomReaderRegistry.getInstance().register(
    Component.class,
    str -> MiniMessage.miniMessage().deserialize(str)
);

public record MessageConfig(
    Component welcomeMessage,
    Component errorMessage
) implements Loadable {}
```

```yaml
welcome-message: "<green>Welcome to the server!</green>"
error-message: "<red>An error occurred!</red>"
```

```java
MessageConfig config = Structura.parse(yaml, MessageConfig.class);
// welcomeMessage and errorMessage are automatically converted to Components
```

## Generic Types with TypeToken

For generic types like `List<Component>`, `Optional<String>`, or `Map<String, Integer>`, use `TypeToken` to preserve full type information:

```java
import fr.traqueur.structura.types.TypeToken;

// Register reader specifically for List<Component>
CustomReaderRegistry.getInstance().register(
    new TypeToken<List<Component>>() {},  // Note the {} - creates anonymous class
    str -> parseComponentList(str)
);

// Register different reader for List<String>
CustomReaderRegistry.getInstance().register(
    new TypeToken<List<String>>() {},
    str -> Arrays.asList(str.split(","))
);
```

**Important**: Always instantiate `TypeToken` with `{}` to create an anonymous class that captures type information:

```java
// ✅ Correct - captures generic type
new TypeToken<List<String>>() {}

// ❌ Wrong - will throw StructuraException
new TypeToken<List<String>>()
```

## Common Use Cases

**Comma-separated lists**:
```java
CustomReaderRegistry.getInstance().register(
    new TypeToken<List<String>>() {},
    str -> Arrays.stream(str.split(","))
                 .map(String::trim)
                 .toList()
);
```

```yaml
tags: "java, yaml, configuration"  # Becomes ["java", "yaml", "configuration"]
```

**Optional values**:
```java
CustomReaderRegistry.getInstance().register(
    new TypeToken<Optional<String>>() {},
    str -> str.isEmpty() ? Optional.empty() : Optional.of(str)
);
```

**Complex parsing**:
```java
CustomReaderRegistry.getInstance().register(
    new TypeToken<Map<String, Integer>>() {},
    str -> Arrays.stream(str.split(","))
                 .map(pair -> pair.split(":"))
                 .collect(Collectors.toMap(
                     parts -> parts[0].trim(),
                     parts -> Integer.parseInt(parts[1].trim())
                 ))
);
```

```yaml
scores: "alice:100, bob:95, charlie:87"  # Becomes {"alice": 100, "bob": 95, "charlie": 87}
```

## Complete Example with Adventure API

```java
public class ServerSetup {
    static {
        // Register once at startup
        CustomReaderRegistry.getInstance().register(
            Component.class,
            str -> MiniMessage.miniMessage().deserialize(str)
        );
    }
}

public record ServerConfig(
    Component motd,
    Component joinMessage,
    List<Component> rules,
    Map<String, Component> customMessages
) implements Loadable {}
```

```yaml
motd: "<gradient:green:blue>Welcome to My Server</gradient>"
join-message: "<green>Welcome, {player}!</green>"
rules:
  - "<yellow>1. Be respectful</yellow>"
  - "<yellow>2. No cheating</yellow>"
  - "<yellow>3. Have fun!</yellow>"
custom-messages:
  afk: "<gray>{player} is now AFK</gray>"
  back: "<green>{player} is back!</green>"
```

## Priority and Fallback

When both generic and non-generic readers are registered, Structura prioritizes the most specific one:

```java
// Fallback for all Box types
registry.register(Box.class, str -> new Box<>("DEFAULT:" + str));

// Specific for Box<String>
registry.register(new TypeToken<Box<String>>() {}, str -> new Box<>("SPECIFIC:" + str));

// When parsing Box<String>, uses the TypeToken reader
// When parsing raw Box, uses the Class reader
```

## Best Practices

1. **Register once**: Register all readers at application startup
2. **Thread-safe**: CustomReaderRegistry is thread-safe
3. **Error handling**: Throw StructuraException for clear error messages:
   ```java
   registry.register(Component.class, str -> {
       try {
           return MiniMessage.miniMessage().deserialize(str);
       } catch (Exception e) {
           throw new StructuraException("Failed to parse: " + str, e);
       }
   });
   ```

4. **Type safety**: Always use specific types in TypeToken, not wildcards:
   ```java
   // ✅ Good
   new TypeToken<List<String>>() {}

   // ❌ Avoid
   new TypeToken<List<?>>() {}
   ```

## Contextual and generic readers

A plain `Reader<T>` receives text. During a read it now also receives the text of a number or a boolean,
so `amount: 100` and `amount: "100"` reach the same reader. A `ContextualReader<T>` sees more: the value
as YAML typed it, the full type requested and the path of the value.

```java
CustomReaderRegistry registry = CustomReaderRegistry.getInstance();

registry.registerContextual(Amount.class, ctx -> {
    ctx.raw();     // 100 (Integer) or "100" (String), as YAML typed it
    ctx.text();    // "100"
    ctx.target();  // TypeToken{Amount}
    ctx.path();    // "shop.offers[2].amount"
    return new Amount(Long.parseLong(ctx.text()));
});
```

A **generic reader** serves every parameterization of a type, instead of one reader per
`Resolvable<Integer>`, `Resolvable<Team>`… It reads the type argument with Structura's own rules
through `ctx.convert(...)`:

```java
registry.registerGeneric(Resolvable.class, ctx ->
        ctx.raw() instanceof String text && text.startsWith("%")
                ? Resolvable.placeholder(text)                       // "%server_pvp%"
                : Resolvable.of(ctx.convert(ctx.typeArgument(0))));  // 20, true, Team...
```

A reader registered for an exact type (`register(new TypeToken<Resolvable<Boolean>>() {}, ...)`) wins over
the generic one. An exception thrown by a reader becomes a `READER` error with the path and line of the value.

## Registries per processor

The registries above are global. A processor can be given its own, looked up before the global ones, so
that two plugins of the same server, or two tests running in parallel, do not share their readers or
sub-types:

```java
CustomReaderRegistry readers = CustomReaderRegistry.create();
readers.register(Component.class, MiniMessage.miniMessage()::deserialize);

PolymorphicRegistries types = PolymorphicRegistries.create();
types.register(Reward.class, registry -> registry.register("money", MoneyReward.class));

StructuraProcessor processor = Structura.builder()
        .readers(readers)
        .polymorphics(types)
        .build();
```
