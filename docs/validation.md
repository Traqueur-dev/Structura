# Validation and errors

## Validation

Validation annotations check a value once it is read. Validation is on by default
(`Structura.builder().withValidation(false)` turns it off) and descends into the records held by lists, maps and
polymorphic components.

```java
public record Shop(
        @Pattern("[a-z-]+") String id,
        @Min(1) @Max(54) int slots,
        @Size(min = 1, max = 3) List<String> tags,
        @NotEmpty String title,
        @Min(value = 0, message = "a price cannot be negative") int price
) implements Loadable {}
```

| Annotation | Applies to | Default message |
|------------|------------|-----------------|
| `@Min(value)` / `@Max(value)` | numbers | `Value must be at least {value}` / `Value must not exceed {value}` |
| `@Size(min, max)` | strings, collections, maps | `Size must be between {min} and {max}` |
| `@Pattern(regex)` | strings | `Value must match pattern {value}` |
| `@NotEmpty` | strings, collections, maps | `Value cannot be empty` |

Each takes a `message`, with the same placeholders. A failed rule is an `INVALID` error, located like any other:

```
1:5: Value must match pattern [a-z-]+ (id)
2:8: Value must not exceed 54 (slots)
5:8: a price cannot be negative (price)
```

A record can also check its values itself, in its compact constructor: an exception thrown there is reported
the same way, at the record's position.

## Errors

Every error raised while reading a document says **where**: the path of the key, its line and column,
the file it comes from, and a stable kind.

```
config.yml:3:12: 'many' is not a number (limits.per-day)
config.yml:8:12: 'cheap' is not a number (offers[1].price)
config.yml:6:5: 'symbol' is required but not provided (currencies.gems.symbol)
```

```java
try {
    AppConfig config = Structura.load(configPath, AppConfig.class);
} catch (StructuraException e) {
    logger.error(e.getMessage());          // config.yml:3:12: 'many' is not a number (limits.per-day)

    e.kind();      // UNKNOWN_KEY, MISSING, WRONG_TYPE, INVALID, READER, SYNTAX (OTHER for API misuse)
    e.path();      // Optional[limits.per-day]
    e.line();      // OptionalInt[3]   (1-based)
    e.column();    // OptionalInt[12]  (1-based)
    e.source();    // Optional[config.yml]
    e.detail();    // 'many' is not a number
}
```

The kind is stable and meant for tools; the wording of a message may improve. An error raised outside
of a document (a registry misuse, a direct call to the validator) keeps its plain message.

### All errors at once

By default a read stops at the first error. A processor built with `collectErrors(true)` carries on and
reports every error of the document together, so a whole file is fixed in one go:

```java
StructuraProcessor processor = Structura.builder().collectErrors(true).build();

try {
    processor.parse(yaml, ShopSettings.class, "shop.yml");
} catch (StructuraErrors e) {             // extends StructuraException
    e.errors().forEach(error -> logger.error(error.getMessage()));
}
```

```
3 errors in shop.yml:
  shop.yml:3:12: 'many' is not a number (limits.per-day)
  shop.yml:8:5: 'item' is required but not provided (offers[1].item)
  shop.yml:12:8: 'lots' is not a number (slots)
```

### Strict keys

Structura ignores keys that no component reads, so a typo such as `max-item: 54` goes unnoticed and the
default value applies. In strict mode an unknown key is an error, with the closest known key suggested:

```java
StructuraProcessor processor = Structura.builder().strictKeys(true).build();
```

```
2:1: unknown key 'max-item' (did you mean 'max-items'?)
3:3: unknown key 'per-dya' under 'limits' (did you mean 'per-day'?)
```

Structura knows exactly which keys each record reads: inline components, the `isKey` component,
`@Options(name)`, polymorphic discriminators and the keys of the selected sub-type, map values and list
elements. The keys of a `Map` stay free, and an inline `Map` absorbs every remaining key.

Configurable enums are checked too: a key that is no constant, and a key of a constant that none of its
fields reads, are both errors (`unknown key 'gold-pluss' (did you mean 'gold-plus'?)`).

A single record (and everything it reads), or an enum, can be made strict without the option:

```java
@Strict
public record ShopSettings(int maxItems, Limits limits) implements Loadable {}
```

### Validating nested records

Validation descends into every record held by a list or a set, a map value or a polymorphic component, at
any depth: a `@Min` on the price of each element of a `List<Offer>` is enforced.

```
5:12: Value must be at least 1 (offers[1].price)
8:13: Value cannot be empty (currencies.gems.symbol)
```

To validate only the components declared as records:

```java
StructuraProcessor processor = Structura.builder().validateNested(false).build();
```
