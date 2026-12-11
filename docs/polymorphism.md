# Polymorphism

One key, several shapes: a `@Polymorphic` interface is read as the sub-type its discriminator names. A sealed interface needs no registration.

**NEW!** Structura supports polymorphic configuration through interfaces and registries, perfect for plugin systems, database drivers, or any scenario where you need different implementations based on YAML content.

## Setting Up Polymorphic Interfaces

1. **Define your polymorphic interface**:

```java
@Polymorphic(key = "type")  // Field name that determines the implementation
public interface DatabaseConfig extends Loadable {
    String getHost();
    int getPort();
}
```

2. **Create concrete implementations**:

```java
public record MySQLConfig(
    @DefaultString("localhost") String host,
    @DefaultInt(3306) int port,
    @DefaultString("mysql") String driver,
    @DefaultBool(true) boolean useSSL
) implements DatabaseConfig {
    @Override public String getHost() { return host; }
    @Override public int getPort() { return port; }
}

public record PostgreSQLConfig(
    @DefaultString("localhost") String host,
    @DefaultInt(5432) int port,
    @DefaultString("postgresql") String driver,
    @DefaultBool(false) boolean ssl
) implements DatabaseConfig {
    @Override public String getHost() { return host; }
    @Override public int getPort() { return port; }
}

public record MongoConfig(
    @DefaultString("localhost") String host,
    @DefaultInt(27017) int port,
    @DefaultString("admin") String authDatabase
) implements DatabaseConfig {
    @Override public String getHost() { return host; }
    @Override public int getPort() { return port; }
}
```

3. **Register implementations**:

```java
// One-time setup (typically in a static block or startup code)
PolymorphicRegistry.create(DatabaseConfig.class, registry -> {
    registry.register("mysql", MySQLConfig.class);
    registry.register("postgresql", PostgreSQLConfig.class);
    registry.register("mongodb", MongoConfig.class);
});
```

A **sealed** interface needs no registration: its sub-types come from its `permits` clause, each under its
simple name in lowercase, or the name given by `@TypeName`. A registry created explicitly always wins.

```java
@Polymorphic(key = "type")
public sealed interface DatabaseConfig extends Loadable permits MySQLConfig, PostgreSQLConfig, MongoConfig {}

@TypeName("mysql") public record MySQLConfig(...) implements DatabaseConfig {}     // type: mysql
@TypeName("postgresql") public record PostgreSQLConfig(...) implements DatabaseConfig {}
@TypeName("mongodb") public record MongoConfig(...) implements DatabaseConfig {}
```

4. **Use in your configuration**:

```java
public record AppConfig(
    String appName,
    DatabaseConfig database,              // Polymorphic interface
    List<DatabaseConfig> backupDatabases  // Collections work too!
) implements Loadable {}
```

## YAML Configuration

```yaml
app-name: "MyApp"
database:
  type: "mysql"              # This determines the implementation
  host: "prod.mysql.com"
  port: 3306
  use-ssl: true
  driver: "com.mysql.cj.jdbc.Driver"

backup-databases:
  - type: "postgresql"       # Different implementation
    host: "backup.postgres.com"
    port: 5432
    ssl: true
  - type: "mongodb"          # Another implementation
    host: "backup.mongo.com"
    port: 27017
    auth-database: "backup"
```

## Automatic Type Resolution

```java
AppConfig config = Structura.parse(yaml, AppConfig.class);

// config.database() is automatically a MySQLConfig instance
MySQLConfig mysql = (MySQLConfig) config.database();
System.out.println("MySQL driver: " + mysql.driver());

// config.backupDatabases() contains PostgreSQLConfig and MongoConfig instances
PostgreSQLConfig postgres = (PostgreSQLConfig) config.backupDatabases().get(0);
MongoConfig mongo = (MongoConfig) config.backupDatabases().get(1);
```

## Advanced Polymorphic Features

**Inline Discriminator Keys**

By default, the discriminator key (e.g., `type`) is placed **inside** the polymorphic field:

```yaml
database:
  type: mysql        # type is inside database
  host: localhost
```

With `inline = true`, the discriminator key is placed **at the same level** as the field:

```java
@Polymorphic(key = "type", inline = true)  // Enable inline mode
public interface DatabaseConfig extends Loadable {
    String getHost();
    int getPort();
}

public record AppConfig(
    String appName,
    DatabaseConfig database
) implements Loadable {}
```

```yaml
type: mysql          # type is at the same level as database
database:
  host: localhost
  port: 3306
```

This makes the configuration clearer by avoiding repetition and improving readability. The inline key can also have a custom name:

```java
@Polymorphic(key = "provider", inline = true)
public interface StorageConfig extends Loadable { /* ... */ }
```

```yaml
provider: s3        # Custom key name at root level
storage:
  bucket: my-bucket
  region: us-east-1
```

**Discriminator as the YAML Key**

With `useKey = true`, the discriminator value itself becomes the YAML key instead of being written as a separate field. This produces a more compact structure, especially for collections and maps:

```java
@Polymorphic(key = "type", useKey = true)
public interface ItemMeta extends Loadable {}
```

For a single field, the discriminator value replaces the field name as the key:

```yaml
trim:                # "trim" is the discriminator value
  material: DIAMOND
  pattern: VEX
```

For a `List<ItemMeta>`, the list is serialized as a map keyed by discriminator value:

```yaml
metadata:
  food:              # "food" is the discriminator value
    nutrition: 8
  potion:            # "potion" is the discriminator value
    color: "#FF0000"
```

For a `Map<String, ItemMeta>`, the existing map key doubles as the discriminator value (no redundant `type` field is written).

**Other Advanced Features**:

- **Custom key names**: Use `@Polymorphic(key = "provider")` for different field names
- **Auto-naming**: `registry.register(MySQLConfig.class)` uses lowercased class name
- **Type safety**: Compile-time guarantees that implementations match the interface
- **Error handling**: Clear messages showing available types when resolution fails
- **Default values**: All `@Default*` annotations work in polymorphic implementations

## The sub-type is the key present (`useKey` + `inline`)

With `@Polymorphic(useKey = true, inline = true)`, there is no discriminator key: exactly **one of the registered
names** is present in the section, and it selects the sub-type.

```java
@Polymorphic(useKey = true, inline = true)
public sealed interface Control extends Loadable permits Toggle, Select, Step {}
public record Toggle(String target) implements Control {}
public record Select(@Options(inline = true) Map<String, String> choice) implements Control {}
public record Step(@Options(inline = true) Map<String, Integer> by) implements Control {}

PolymorphicRegistry.create(Control.class, r -> {
    r.register("toggle", Toggle.class); r.register("select", Select.class); r.register("step", Step.class);
});

public record Button(String label, @Options(optional = true) String when,
                     @Options(inline = true, optional = true) Control control) implements Loadable {}
```

```yaml
buttons:
  - { label: "Players", when: tab=chat, toggle: view.chat-players }  # Toggle[target=view.chat-players]
  - { label: "Chat", select: { tab: chat } }                          # Select[choice={tab=chat}]
  - { label: "+1", step: { quantity: 1 } }                            # Step[by={quantity=1}]
  - { label: "Decor" }                                                # control = null (optional)
```

Which node the sub-type reads:

- **a sub-type with a component named like the key reads the whole section** — handy for a map value:

  ```java
  @Polymorphic(useKey = true, inline = true)
  public sealed interface StateDef extends Loadable permits Choice, Range, Flag {}
  public record Choice(List<String> choice, @Options(optional = true) String initial) implements StateDef {}
  public record Range(List<Integer> range, @DefaultInt(0) int initial) implements StateDef {}
  public record Flag(boolean flag) implements StateDef {}

  public record Menu(Map<String, StateDef> state) implements Loadable {}
  ```

  ```yaml
  state:
    tab:      { choice: [chat, notifications], initial: chat }   # Choice
    quantity: { range: [1, 64], initial: 1 }                     # Range
    preview:  { flag: false }                                    # Flag
  ```

- **any other sub-type reads the value of the key**: a section (`select: { tab: chat }`), or a single value read
  into its only component (`toggle: view.chat-players` for `Toggle(String target)`). A sub-type with several
  components, or with an inline one, refuses a single value.

On an inline component the key sits next to the parent's keys; anywhere else (a map value, a list element, a
plain component) the value's own section holds it. The errors:

```
1:1: 'control' is required but not provided: set one of toggle, select, step (control)
2:44: 'toggle' and 'select' cannot both be set under 'buttons[0]': a Control is one of toggle, select, step
2:8: 'creak' cannot be read as a Sound, which reads name, volume: write a section under 'sound' (sound)
2:25: unknown key 'toogle' under 'buttons[0]' (did you mean 'toggle'?)        # strict mode
```

An optional inline component with no registered key is `null`. It cannot live next to an inline catch-all map.
The writer writes the sub-type's key, then its value; the schema offers exactly one of the keys.

## Use Cases

- **Database drivers**: Switch between MySQL, PostgreSQL, MongoDB based on configuration
- **Payment providers**: Different implementations for Stripe, PayPal, etc.
- **Logging backends**: File, console, remote logging with different configurations
- **Plugin systems**: Load different plugin implementations based on type
- **Cloud providers**: AWS, Azure, GCP with provider-specific settings

## Example: a plugin system

```java
@Polymorphic(key = "provider")
public interface PaymentProvider extends Loadable {
    String getName();
    boolean processPayment(BigDecimal amount);
}

public record StripeProvider(
    @DefaultString("Stripe") String name,
    String apiKey,
    @DefaultBool(false) boolean testMode
) implements PaymentProvider {
    @Override public String getName() { return name; }
    @Override public boolean processPayment(BigDecimal amount) { /* implementation */ }
}

public record PayPalProvider(
    @DefaultString("PayPal") String name,
    String clientId,
    String clientSecret
) implements PaymentProvider {
    @Override public String getName() { return name; }
    @Override public boolean processPayment(BigDecimal amount) { /* implementation */ }
}

// Setup
PolymorphicRegistry.create(PaymentProvider.class, registry -> {
    registry.register("stripe", StripeProvider.class);
    registry.register("paypal", PayPalProvider.class);
});

// Configuration
public record PaymentConfig(
    PaymentProvider primaryProvider,
    List<PaymentProvider> fallbackProviders
) implements Loadable {}
```

```yaml
# payment.yml
primary-provider:
  provider: "stripe"
  api-key: "sk_live_..."
  test-mode: false

fallback-providers:
  - provider: "paypal"
    client-id: "paypal_client_..."
    client-secret: "paypal_secret_..."
  - provider: "stripe"
    api-key: "sk_test_..."
    test-mode: true
```
