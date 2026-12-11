# Structura and Jackson

Jackson is the reference for data binding in Java, and it reads YAML through `jackson-dataformat-yaml`. This
page reads the same configuration file with both, the way each is meant to be used, and shows what a server
owner sees when they make a mistake. The messages below were produced by running both programs on Java 21,
with Jackson 2.20 and Hibernate Validator 9.0.

## The configuration

A shop with a name, a page size between 1 and 54 that defaults to 27, a restock delay that defaults to
30 minutes, and offers whose price is at least 1.

```yaml
name: Market
max-items: 54
offers:
  - item: diamond
    price: 120
```

## With Jackson

Dependencies: `jackson-dataformat-yaml`, `jackson-datatype-jsr310` for `Duration`, and Hibernate Validator with
an expression language implementation for the constraints.

```java
public record Shop(@NotNull String name,
                   @Min(1) @Max(54) int maxItems,
                   Duration restock,
                   @NotNull @Valid List<Offer> offers) {
    public Shop {
        // No default annotations: an absent key is 0 or null
        if (maxItems == 0) maxItems = 27;
        if (restock == null) restock = Duration.ofMinutes(30);
    }
}

public record Offer(@NotNull String item, @Min(1) int price) {}

ObjectMapper mapper = new ObjectMapper(new YAMLFactory())
        .registerModule(new JavaTimeModule())
        .setPropertyNamingStrategy(PropertyNamingStrategies.KEBAB_CASE);

Shop shop = mapper.readValue(file.toFile(), Shop.class);

try (ValidatorFactory factory = Validation.buildDefaultValidatorFactory()) {
    Set<ConstraintViolation<Shop>> violations = factory.getValidator().validate(shop);
    // report them yourself
}
```

## With Structura

Dependency: `structura-core`.

```java
@Strict
public record Shop(String name,
                   @Min(1) @Max(54) @DefaultInt(27) int maxItems,
                   @Default("30m") Duration restock,
                   List<Offer> offers) implements Loadable {}

public record Offer(String item, @Min(1) int price) implements Loadable {}

Shop shop = Structura.load(file, Shop.class);
```

Validation is on by default; `@Strict` turns unknown keys into errors. To report every error of the file at once:
`Structura.with(Structura.builder().collectErrors(true).build())`.

## The same mistakes, side by side

### A typo in a key

```yaml
name: Market
max-item: 54
```

Jackson (it fails on unknown properties by default; note the position, the end of the document, not line 2):

```
Unrecognized field "max-item" (class Shop), not marked as ignorable (4 known properties: "name", "max-items", "restock", "offers"])
 at [Source: (File); line: 6, column: 1] (through reference chain: Shop["max-item"])
```

Structura:

```
shop.yml:2:1: unknown key 'max-item' (did you mean 'max-items'?)
```

### A word where a number goes

```yaml
max-items: many
```

Jackson:

```
Cannot deserialize value of type `int` from String "many": not a valid `int` value
 at [Source: (File); line: 2, column: 12] (through reference chain: Shop["max-items"])
```

Structura:

```
shop.yml:2:12: 'many' is not a number (max-items)
```

### Values out of range

```yaml
max-items: 60
offers:
  - item: diamond
    price: 0
```

Jackson reads the file; Hibernate Validator then reports the Java property names, without file or line:

```
maxItems: must be less than or equal to 54
offers[0].price: must be greater than or equal to 1
```

Structura, with errors collected:

```
2 errors in shop.yml:
  shop.yml:2:12: Value must not exceed 54 (max-items)
  shop.yml:5:12: Value must be at least 1 (offers[0].price)
```

### A duration written the way people write it

```yaml
restock: 30m
```

Jackson's `JavaTimeModule` reads ISO-8601 (`PT30M`) or a number of seconds:

```
Cannot deserialize value of type `java.time.Duration` from String "30m": Failed to deserialize java.time.Duration: (java.time.format.DateTimeParseException) Text cannot be parsed to a Duration
 at [Source: (File); line: 2, column: 10] (through reference chain: Shop["restock"])
```

Structura reads `30m`, as well as `1h30m`, `250ms` and `PT30M`.

## What Structura adds

- defaults declared on the component, `@DefaultInt(27)` or `@Default("30m")`, instead of a compact constructor;
- validation and reading in one call, each error at the line of the value, in the file's key names;
- every error of a file at once, so a person fixes it in one pass;
- a suggestion for an unknown key;
- a writer that generates the default file with your descriptions as comments, and updates a file a person
  wrote without losing their comments;
- polymorphic sections without type annotations on every sub-type: a sealed interface is enough;
- a JSON Schema of the configuration for editor autocompletion.

## When Jackson is the better choice

- **JSON, or several formats.** Structura reads YAML only.
- **Data exchanged between programs**: API payloads, messages, files nobody edits by hand. Jackson's speed,
  streaming API and ecosystem matter more there than the wording of an error.
- **Classes you do not control, or mutable beans.** Jackson binds almost anything, with mix-ins for the rest;
  Structura reads records that implement `Loadable`, on purpose.
- **An application that already uses Jackson everywhere.** One mapper, one set of conventions.

Structura is built for one thing: configuration files that people edit. If that is your case, the difference is
in the messages above.
