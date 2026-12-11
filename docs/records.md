# Records and keys

How a record maps to a YAML document: key names, defaults, optional keys, flattening, collections, the value types read without a custom reader, configurable enums and layered sources.

## Basic Usage

1. **Define your configuration record**:

```java
import fr.traqueur.structura.api.Loadable;

public record AppConfig(
        @DefaultString("MyApp") String appName,
        @DefaultInt(8080) int port,
        @DefaultBool(false) boolean enableSsl,
        DatabaseConfig database
) implements Loadable {
}

public record DatabaseConfig(
        String host,
        @DefaultInt(5432) int port,
        String database,
        @DefaultString("postgres") String username
) implements Loadable {
}
```

2. **Create your YAML configuration**:

```yaml
# config.yml
app-name: "Production App"
port: 9000
enable-ssl: true
database:
  host: "db.production.com"
  port: 5432
  database: "myapp_prod"
  username: "app_user"
```

3. **Load and use your configuration**:

```java
import fr.traqueur.structura.api.Structura;

// Load from file
AppConfig config = Structura.load(Path.of("config.yml"), AppConfig.class);

// Load from resources
AppConfig config = Structura.loadFromResource("/config.yml", AppConfig.class);

// Parse from string
String yamlContent = "app-name: Test\nport: 3000";
AppConfig config = Structura.parse(yamlContent, AppConfig.class);

// Use your configuration
System.out.println("Starting " + config.appName() + " on port " + config.port());
```

## Default Values

Use annotation-based default values for optional configuration:

```java
public record ServerConfig(
    @DefaultString("localhost") String host,
    @DefaultInt(8080) int port,
    @DefaultBool(false) boolean ssl,
    @DefaultLong(30000L) long timeout,
    @DefaultDouble(1.5) double retryMultiplier
) implements Loadable {}
```

`@Default` gives any type read from a single value its default, written as it would be in the file and read the
same way — durations, UUIDs, URIs, paths, decimals, dates, enums, or a type with a custom reader:

```java
public record Server(
    @Default("30s") Duration timeout,
    @Default("https://api.example.com") URI endpoint,
    @Default("19.90") BigDecimal price,
    @Default("2026-01-01") LocalDate since,
    @Default("info") Level level
) implements Loadable {}
```

A text that does not fit the type is reported at the key when it is absent (`'timeout': soon is not a duration`).
The schema and `saveDefault()` show it as written.

`@DefaultEmpty` makes an absent `List`, `Set`, `Collection` or `Map` empty (and immutable), instead of missing
or null:

```java
public record Dialog(@DefaultEmpty List<Body> body, @DefaultEmpty Map<String, Input> inputs) implements Loadable {}
```

On any other type it is an error: `@DefaultEmpty on Dialog.title: @DefaultEmpty applies to a List, Set,
Collection or Map, not String`.

## Custom Field Names

Override automatic kebab-case conversion:

```java
public record CustomConfig(
    @Options(name = "app-name") String applicationName,
    @Options(name = "db-config") DatabaseConfig databaseConfiguration
) implements Loadable {}
```

## Field Name Mapping

Structura automatically converts between Java camelCase and YAML kebab-case:

| Java Field | YAML Key |
|------------|----------|
| `appName` | `app-name` |
| `databaseUrl` | `database-url` |
| `enableHttps` | `enable-https` |
| `maxRetryCount` | `max-retry-count` |

Override this behavior with `@Options(name = "custom-name")`.

The exact rule: a hyphen goes between a lowercase letter and the uppercase letter that follows it, then
the whole name is lowercased. Nothing else splits a name — not a digit, not a run of capitals:

| Java Field | YAML Key |
|------------|----------|
| `httpURL` | `http-url` |
| `HTTPServer` | `httpserver` |
| `myHTTPServer` | `my-httpserver` |
| `level2Cap` | `level2cap` |

Enum constants are converted from snake_case: `MYSQL_DATABASE` → `mysql-database`.

Tools that must land on the same keys as Structura (a key checker, a schema generator) use the rule itself:

```java
String key = Structura.keyOf(ShopSettings.class.getRecordComponents()[0]);   // "max-items"
String constantKey = Structura.keyOf(DatabaseType.MYSQL_DATABASE);           // "mysql-database"
```

## Inline Fields (Field Flattening)

Use `@Options(inline = true)` to flatten nested record fields to the parent level, avoiding unnecessary nesting:

**Without inline (default behavior):**
```java
public record ServerInfo(
    String host,
    @DefaultInt(8080) int port
) implements Loadable {}

public record AppConfig(
    String appName,
    ServerInfo server  // NOT inline
) implements Loadable {}
```

```yaml
app-name: MyApp
server:           # Nested under "server" key
  host: localhost
  port: 8080
```

**With inline:**
```java
public record AppConfig(
    String appName,
    @Options(inline = true) ServerInfo server  // Fields flattened to root
) implements Loadable {}
```

```yaml
app-name: MyApp
host: localhost   # server.host is at root level
port: 8080        # server.port is at root level
```

**Multiple inline fields:**
```java
public record ServerInfo(
    String host,
    @DefaultInt(8080) int port
) implements Loadable {}

public record DatabaseInfo(
    String host,
    @DefaultInt(5432) int port,
    String database
) implements Loadable {}

public record AppConfig(
    String appName,
    @Options(inline = true) ServerInfo server,
    @Options(inline = true) DatabaseInfo database
) implements Loadable {}
```

```yaml
app-name: MyApp
host: api.example.com     # Shared by both server and database
port: 9000                # Shared by both server and database
database: production_db   # Specific to database
```

Both `server` and `database` will use the same `host` and `port` values from the flattened structure.

**Mixing inline and nested fields:**
```java
public record AppConfig(
    String appName,
    @Options(inline = true) ServerInfo server,   // Inline
    DatabaseInfo database                         // Nested
) implements Loadable {}
```

```yaml
app-name: MyApp
host: api.example.com    # server.host (inline)
port: 8443               # server.port (inline)
database:                # database is nested
  host: db.example.com
  port: 5432
  database: app_db
```

### Catch-all maps

`@Options(inline = true)` on a `Map` turns it into the **catch-all of its node**: it absorbs every key that no sibling component claims. A component with free-form keys therefore no longer needs an envelope key of its own.

```java
public record Greeting(
    @Options(optional = true) String comment,
    @Options(inline = true) Map<String, String> byLocale
) implements Loadable {}
```

```yaml
comment: "greeting shown on join"   # the declared component
fr_FR: "Bienvenue"                  # ─┐
en_US: "Welcome"                    # ─┴ byLocale
```

A sibling claims its **effective** name, so `@Options(name = "...")` is honoured — rename `comment` to `note` and `comment` becomes an ordinary data key for the map. The computation is recursive: an inline sibling record reads its own fields at that same level, so those names are claimed too.

Values go through the map's generic value type, exactly as anywhere else, so `Map<String, List<String>>` and `Map<String, SomeRecord>` both work. A catch-all map is **never null**: with nothing left to absorb it is simply empty. It can be declared anywhere in the record.

Two shapes are **rejected at load time**, because they would produce a wrong but plausible result:

- **two inline maps in the same record** — nothing says how to split the remaining keys between them;
- **an inline map next to a fully inline polymorphic field** (`@Options(inline = true)` + `@Polymorphic(inline = true)`) — the keys of that field are only known once its discriminator has been read, so the map would silently swallow them.

### Inline on an enum field

The same annotation on a field of a `Loadable` **enum** means "the whole node of the constant is this field's value": a scalar goes through the custom readers, a map through the converter — minus the keys the sibling fields claim, exactly like an inline component of a record. This is what lets one key accept both a short and a long form:

```java
public enum Messages implements Loadable {
    GREETING, BYE;

    @Options(inline = true)   public LocalizedText value;   // a record with an inline Map<String, String>
    @Options(optional = true) public String comment;        // a sibling: keeps its own key
}
```

```yaml
greeting: "Bonjour"          # short form: the reader registered for LocalizedText builds it
bye:                         # long form: the node minus `comment` becomes the record
  fr_FR: "Au revoir"
  en_US: "Goodbye"
  comment: "sent on quit"
```

Without the annotation a map under a constant is read as the **container of the fields** (`bye: { value: … }`): a long form would be silently ignored and the Java literal kept. Two inline fields in the same enum are rejected at load time.

## Key-based Mapping

Use `@Options(isKey = true)` to create flexible YAML structures where keys become field values or where complex objects can be flattened.

### Simple Key Mapping

For simple types (String, int, etc.), the YAML key becomes the field value:

```java
public record DatabaseConnection(
    @Options(isKey = true) String name,
    String host,
    @DefaultInt(5432) int port
) implements Loadable {}
```

```yaml
# The key "production" becomes the value of the "name" field
production:
  host: "prod.db.example.com"
  port: 5432
```

```java
DatabaseConnection config = Structura.parse(yaml, DatabaseConnection.class);
// config.name() returns "production"
// config.host() returns "prod.db.example.com"
// config.port() returns 5432
```

### Complex Object Flattening

For complex types (records implementing Loadable), fields are flattened to the same level:

```java
public record ServerInfo(
    String host,
    @DefaultInt(8080) int port,
    @DefaultString("http") String protocol
) implements Loadable {}

public record AppConfig(
    @Options(isKey = true) ServerInfo server,  // Complex object as key
    String appName,
    @DefaultBool(false) boolean debugMode
) implements Loadable {}
```

```yaml
# Flattened structure - server fields at root level
host: "api.example.com"
port: 9000
protocol: "https"
app-name: "MyApp"
debug-mode: true
```

```java
AppConfig config = Structura.parse(yaml, AppConfig.class);
// config.server().host() returns "api.example.com"
// config.server().port() returns 9000
// config.server().protocol() returns "https"
// config.appName() returns "MyApp"
// config.debugMode() returns true
```

## Optional Fields

Mark fields as optional to avoid exceptions when missing:

```java
public record FlexibleConfig(
    String required,
    @Options(optional = true) String optional,
    @Options(optional = true) @DefaultString("fallback") String optionalWithDefault
) implements Loadable {}
```

An `Optional<T>` component is optional too, and is never null: an absent or null key gives
`Optional.empty()`, a present one is read as `T`.

```java
public record Contact(String name, Optional<String> email, Optional<Duration> retry) implements Loadable {}
```

## Common Value Types

These JDK types are read without a custom reader, and written back by `structura-writer`:

| Type | YAML | Notes |
|------|------|-------|
| `UUID` | `123e4567-e89b-12d3-a456-426614174000` | |
| `URI` | `https://api.example.com/v1` | |
| `Path` | `/var/lib/app` | |
| `BigDecimal` | `19.95` or `"19.90"` | an unquoted decimal goes through a `double`: quote it to keep trailing zeros or more than 15 digits (the writer does) |
| `BigInteger` | `123456789012345678901234567890` | |
| `LocalDate` | `2026-01-05` | |
| `LocalDateTime` | `2026-01-05T10:15:30` | |
| `Instant` | `2026-01-05T10:15:30Z` | |
| `Duration` | `30s`, `5m`, `1h30m`, `2d`, `250ms`, `1h 30m`, `PT30S` | units from largest to smallest, each once; a bare number is refused |

The schema describes them too: `format: uuid`, `uri` and `date-time` in the JSON Schema, and a pattern for a duration.

## Collections

Structura supports all common collection types:

```yaml
# collections.yml
servers:
  - "server1.example.com"
  - "server2.example.com"
ports:
  - 8080
  - 8443
  - 9000
environment-vars:
  JAVA_HOME: "/usr/lib/jvm/java-21"
  PATH: "/usr/local/bin:/usr/bin"
database-configs:
  - host: "primary.db"
    port: 5432
  - host: "secondary.db"
    port: 5432
```

```java
public record ClusterConfig(
    List<String> servers,
    Set<Integer> ports,
    Map<String, String> environmentVars,
    List<DatabaseConfig> databaseConfigs
) implements Loadable {}
```

## Configuration Enums

Create enums that can be populated with configuration data:

```java
public enum DatabaseType implements Loadable {
    MYSQL, POSTGRESQL, MONGODB;
    
    @Options(optional = true) public String driver;
    @DefaultInt(0) public int defaultPort;
    @Options(optional = true) public Map<String, String> properties;
}
```

```yaml
# database-types.yml
mysql:
  driver: "com.mysql.cj.jdbc.Driver"
  default-port: 3306
  properties:
    useSSL: "true"
    serverTimezone: "UTC"
postgresql:
  driver: "org.postgresql.Driver"
  default-port: 5432
  properties:
    ssl: "false"
```

```java
// Populate enum constants
Structura.parseEnum(yamlContent, DatabaseType.class);

// Use populated enum
String mysqlDriver = DatabaseType.MYSQL.driver;
int postgresPort = DatabaseType.POSTGRESQL.defaultPort;
```

## Layered Sources (defaults + overrides)

Read a default shipped in the jar and the server's file on top of it, in one call and without rewriting
any text:

```java
ShopSettings settings = Structura.parse(List.of(
        Source.ofResource("/config.yml"),             // shown as "config.yml (jar)"
        Source.of(dataFolder.resolve("config.yml"))   // the server's file
), ShopSettings.class);

// when Structura is loaded by another class loader than your code, read through one of your classes
Source.ofResource(MyPlugin.class, "/config.yml")

// or with explicit names
processor.parse(List.of(Source.of("config.yml (jar)", defaults), Source.of("config.yml", server)), ShopSettings.class);
```

- sections are merged key by key, at every depth;
- a list or a single value of an upper layer replaces the one below;
- each error names the layer, and the line in that layer, of the faulty value:
  `config.yml (jar):4:13: 'lots' is not a number (limits.per-week)`;
- strict mode checks the keys of every layer.

## Configuration Examples

### Complete Application Configuration

```java
public record ApplicationConfig(
    @DefaultString("MyApplication") String appName,
    @DefaultString("1.0.0") String version,
    ServerConfig server,
    DatabaseConfig database,      // Polymorphic interface
    @Options(optional = true) List<String> features,
    @Options(optional = true) Map<String, String> customProperties
) implements Loadable {}

public record ServerConfig(
    @DefaultString("localhost") String host,
    @DefaultInt(8080) int port,
    @DefaultBool(false) boolean enableSsl,
    @DefaultString("/") String contextPath
) implements Loadable {}

// DatabaseConfig is the polymorphic interface from examples above
```

```yaml
# application.yml
app-name: "Production Service"
version: "2.1.0"
server:
  host: "0.0.0.0"
  port: 9090
  enable-ssl: true
  context-path: "/api/v1"
database:
  type: "postgresql"  # Polymorphic resolution
  host: "db.example.com"
  port: 5432
  database: "myapp"
  username: "app_user"
  password: "secure_password"
features:
  - "feature-a"
  - "feature-b"
  - "experimental-feature"
custom-properties:
  cache.ttl: "3600"
  logging.level: "INFO"
```
