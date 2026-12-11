package fr.traqueur.structura.writers.serializer;

import fr.traqueur.structura.annotations.Options;
import fr.traqueur.structura.annotations.Polymorphic;
import fr.traqueur.structura.api.Loadable;
import fr.traqueur.structura.types.DurationFormat;
import fr.traqueur.structura.exceptions.StructuraException;
import fr.traqueur.structura.mapping.FieldMapper;
import fr.traqueur.structura.mapping.Polymorphism;
import fr.traqueur.structura.references.Reference;
import fr.traqueur.structura.registries.PolymorphicRegistries;
import fr.traqueur.structura.registries.PolymorphicRegistry;
import fr.traqueur.structura.schema.Schema;
import fr.traqueur.structura.schema.SchemaBuilder;
import fr.traqueur.structura.types.TypeToken;
import fr.traqueur.structura.writers.exceptions.StructuraWriterException;
import fr.traqueur.structura.writers.factory.DefaultInstanceFactory;
import fr.traqueur.structura.writers.registries.CustomWriterRegistry;
import org.yaml.snakeyaml.DumperOptions;
import org.yaml.snakeyaml.Yaml;

import org.yaml.snakeyaml.nodes.Node;

import java.io.StringWriter;
import java.lang.reflect.*;

import java.math.BigDecimal;
import java.net.URI;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * Serializes a {@link Loadable} record to a YAML string.
 *
 * <p>Supports the full symmetric set of features that the Structura reader understands:</p>
 * <ul>
 *   <li>camelCase → kebab-case key conversion</li>
 *   <li>{@code @Options(inline = true)} — flattens a sub-record's fields into the parent map</li>
 *   <li>{@code @Options(inline = true)} on a {@code Map} — catch-all map: its entries are written
 *       at the parent level and the field name is dropped</li>
 *   <li>{@code @Options(optional = true)} — null fields are silently omitted</li>
 *   <li>{@code @Options(name = "...")} — overrides the YAML key for a field</li>
 *   <li>{@code @Options(isKey = true)} simple — record serialized as {@code {keyValue: {otherFields}}}</li>
 *   <li>{@code @Options(isKey = true)} complex — key sub-record's fields flattened at same level</li>
 *   <li>{@code @Polymorphic} standard — discriminator written <em>inside</em> the nested map</li>
 *   <li>{@code @Polymorphic(inline = true)} — discriminator written at the <em>parent</em> level</li>
 *   <li>{@code @Polymorphic(inline = true)} + {@code @Options(inline = true)} — fully inline:
 *       discriminator and all concrete fields at parent level</li>
 *   <li>{@code @Polymorphic(useKey = true)} — discriminator value becomes the YAML key</li>
 *   <li>{@link java.time.LocalDate} / {@link java.time.LocalDateTime} / {@link java.time.Instant} — ISO-8601 strings</li>
 *   <li>{@link java.time.Duration} — the short form ({@code 1h30m}), ISO-8601 when it has none</li>
 *   <li>{@link java.util.UUID}, {@link java.net.URI}, {@link java.nio.file.Path} — their text</li>
 *   <li>{@link java.math.BigDecimal}, {@link java.math.BigInteger} — numbers; a decimal a {@code double} would
 *       not give back exactly is quoted, so that every digit is read back</li>
 *   <li>{@link java.util.Optional} — its value; an empty one is not written</li>
 *   <li>{@link java.lang.Enum} — snake_case name converted to kebab-case</li>
 *   <li>{@link fr.traqueur.structura.references.Reference} — serialized as its key string</li>
 * </ul>
 *
 * <p>Custom types can be handled by registering a {@link fr.traqueur.structura.writers.writer.Writer}
 * in {@link CustomWriterRegistry}.</p>
 *
 * @deprecated internal to Structura, not part of its API: it moves to {@code fr.traqueur.structura.writer.internal}
 *             in 3.0, where it can no longer be used. Go through {@link fr.traqueur.structura.api.Structura}.
 */
@Deprecated(since = "2.12.0", forRemoval = true)
public class LoadableSerializer {

    private static final DateTimeFormatter DATE_FORMATTER      = DateTimeFormatter.ISO_LOCAL_DATE;
    private static final DateTimeFormatter DATE_TIME_FORMATTER = DateTimeFormatter.ISO_LOCAL_DATE_TIME;

    private final FieldMapper fieldMapper;
    private final CustomWriterRegistry writers;
    private final PolymorphicRegistries polymorphics;
    private final DumperOptions dumperOptions;

    /** Creates a serializer that uses the global registries only. */
    public LoadableSerializer() {
        this(null, null);
    }

    /**
     * Creates a serializer with its own registries.
     *
     * @param writers this serializer's own writer registry, looked up before the global one, or null
     * @param polymorphics this serializer's own polymorphic registries, looked up before the global ones, or null
     */
    public LoadableSerializer(CustomWriterRegistry writers, PolymorphicRegistries polymorphics) {
        this.writers = writers;
        this.polymorphics = polymorphics;
        this.fieldMapper = new FieldMapper();
        DumperOptions opts = new DumperOptions();
        opts.setDefaultFlowStyle(DumperOptions.FlowStyle.BLOCK);
        opts.setIndent(2);
        opts.setExplicitStart(false);
        this.dumperOptions = opts;
    }

    /**
     * A {@link Yaml} instance is not thread-safe, and a serializer is shared (the global writer is): each
     * dump gets its own.
     */
    private String dump(Object data) {
        return new Yaml(dumperOptions).dump(data);
    }

    /**
     * Converts {@code config} to the plain YAML values it is written as: maps with the same keys the
     * reader reads, lists and scalars.
     *
     * @param config the record to convert
     * @return its content, in the order of its components
     */
    public Map<String, Object> toData(Loadable config) {
        Objects.requireNonNull(config, "config cannot be null");
        return toMap(config, "");
    }

    /**
     * Serializes {@code config} to a block-style YAML string.
     *
     * @param config the configuration
     * @return its YAML text
     */
    public String toYaml(Loadable config) {
        Objects.requireNonNull(config, "config cannot be null");
        Map<String, Object> data = toMap(config, "");
        DumperOptions options = commentedOptions();
        Yaml yaml = new Yaml(options);
        Node root = yaml.represent(data);
        DescriptionComments.annotate(root, schemaOf(config.getClass()), node -> true);
        StringWriter out = new StringWriter();
        yaml.serialize(root, out);
        return out.toString();
    }

    /**
     * Describes a record with this serializer's polymorphic registries, then the global ones: the keys
     * it is written with and their descriptions.
     *
     * @param type the record
     * @return its schema
     */
    public Schema schemaOf(Class<?> type) {
        return new SchemaBuilder(polymorphicType -> {
            if (polymorphics != null) {
                Optional<? extends PolymorphicRegistry<?>> own = polymorphics.find(polymorphicType);
                if (own.isPresent()) {
                    return Optional.of(own.get());
                }
            }
            return PolymorphicRegistries.global().find(polymorphicType).map(registry -> registry);
        }, generic -> false).describe(type);
    }

    private DumperOptions commentedOptions() {
        DumperOptions options = new DumperOptions();
        options.setDefaultFlowStyle(dumperOptions.getDefaultFlowStyle());
        options.setIndent(dumperOptions.getIndent());
        options.setExplicitStart(dumperOptions.isExplicitStart());
        options.setProcessComments(true);
        return options;
    }

    // -------------------------------------------------------------------------
    // Core record → Map conversion
    // -------------------------------------------------------------------------

    /**
     * Converts any record to a {@code Map<String, Object>} that SnakeYAML can dump.
     *
     * <p>When the record has a component marked {@code @Options(isKey = true)}, delegates to
     * {@link #toMapWithKeyComponent} which handles both simple-key and complex-key variants.</p>
     */
    private Map<String, Object> toMap(Object obj, String path) {
        Class<?> clazz = obj.getClass();
        if (!clazz.isRecord()) {
            throw new StructuraWriterException("Cannot serialize non-record type: " + clazz.getName());
        }

        RecordComponent[] components  = clazz.getRecordComponents();
        Constructor<?>    constructor = clazz.getDeclaredConstructors()[0];
        Parameter[]       parameters  = constructor.getParameters();

        RecordComponent keyComponent = fieldMapper.findKeyComponent(components);
        if (keyComponent != null) {
            return toMapWithKeyComponent(obj, components, parameters, keyComponent, path);
        }

        Map<String, Object> result = new LinkedHashMap<>();
        for (int i = 0; i < components.length; i++) {
            contributeToMap(result, components[i], parameters[i], readField(components[i], obj), path);
        }
        return result;
    }

    /**
     * Serializes a record that has a component marked {@code @Options(isKey = true)}.
     *
     * <ul>
     *   <li><b>Simple key</b> (String / primitive): returns {@code {keyValue: {otherFields}}}</li>
     *   <li><b>Complex key</b> (record type): flattens the key sub-record's fields alongside the
     *       other fields at the same level</li>
     * </ul>
     */
    private Map<String, Object> toMapWithKeyComponent(Object obj, RecordComponent[] components,
                                                       Parameter[] parameters,
                                                       RecordComponent keyComponent, String path) {
        Class<?> keyType = keyComponent.getType();

        if (keyType.isRecord()) {
            // Complex key: flatten key-record fields alongside other fields
            Map<String, Object> result = new LinkedHashMap<>();
            for (int i = 0; i < components.length; i++) {
                RecordComponent comp  = components[i];
                Object          value = readField(comp, obj);
                if (comp.getName().equals(keyComponent.getName())) {
                    if (value != null) result.putAll(toMap(value, path));
                } else {
                    contributeToMap(result, comp, parameters[i], value, path);
                }
            }
            return result;
        }

        // Simple key: { keyValue → { otherFields } }
        Object              keyValue    = readField(keyComponent, obj);
        Map<String, Object> otherFields = new LinkedHashMap<>();
        int                 keyIdx      = findComponentIndex(components, keyComponent);
        String              entryPath   = join(path, keyValue != null ? keyValue.toString() : "");
        for (int i = 0; i < components.length; i++) {
            if (i != keyIdx) {
                contributeToMap(otherFields, components[i], parameters[i], readField(components[i], obj), entryPath);
            }
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put(keyValue != null ? keyValue.toString() : "", otherFields.isEmpty() ? null : otherFields);
        return result;
    }

    // -------------------------------------------------------------------------
    // Per-field contribution
    // -------------------------------------------------------------------------

    /**
     * Adds the serialized representation of a single record component to {@code result}.
     *
     * <p>Dispatch (in priority order):</p>
     * <ol>
     *   <li>{@code @Options(inline=true)} + concrete Loadable record → flatten sub-fields</li>
     *   <li>{@code @Options(inline=true)} + {@code Map} → entries written at parent level, key dropped</li>
     *   <li>{@code @Options(inline=true)} + {@code @Polymorphic(inline=true)} → fully inline</li>
     *   <li>{@code @Polymorphic(useKey=true)} → discriminator value becomes the YAML key</li>
     *   <li>{@code @Polymorphic(inline=true)} → discriminator at parent, fields under key</li>
     *   <li>{@code @Polymorphic} standard → discriminator inside nested map</li>
     *   <li>Everything else → normal key/value</li>
     * </ol>
     */
    private void contributeToMap(Map<String, Object> result, RecordComponent component,
                                  Parameter parameter, Object value, String path) {
        Options  opts     = parameter.getAnnotation(Options.class);
        boolean  isInline = opts != null && opts.inline();
        Class<?> type     = component.getType();
        String   key      = fieldMapper.getEffectiveFieldName(parameter, component.getName());
        String   keyPath  = join(path, key);

        if (value == null) {
            // Optional null fields are silently omitted; non-optional nulls are written explicitly
            if (opts == null || !opts.optional()) {
                result.put(key, null);
            }
            return;
        }
        if (value instanceof Optional<?> optional && optional.isEmpty()) {
            // An empty Optional<T> is an absent key
            return;
        }

        // ── @Options(inline = true) ──────────────────────────────────────────
        if (isInline) {
            if (type.isRecord() && Loadable.class.isAssignableFrom(type)) {
                result.putAll(toMap(value, path));
            } else if (Map.class.isAssignableFrom(type)) {
                // Catch-all map: its entries are poured at the parent level and the field
                // name is dropped, mirroring how the reader absorbs the unclaimed keys
                Object entries = serializeValue(value, component.getGenericType(), path);
                if (entries instanceof Map<?, ?> entryMap) {
                    entryMap.forEach((k, v) -> result.put(k.toString(), v));
                } else {
                    result.put(key, entries);
                }
            } else if (Polymorphism.isKeySelected(type)) {
                // The key of the sub-type sits next to the other keys, its value under it
                result.putAll(keySelectedForm(value, type, path));
            } else if (isPolymorphicInterface(type)) {
                Polymorphic poly = type.getAnnotation(Polymorphic.class);
                if (poly.inline()) {
                    // Fully inline: discriminator + all concrete fields at parent level
                    result.put(poly.key(), lookupRegisteredName(value.getClass(), type));
                    result.putAll(toMap(value, path));
                } else {
                    result.put(key, serializeValue(value, component.getGenericType(), keyPath));
                }
            } else {
                result.put(key, serializeValue(value, component.getGenericType(), keyPath));
            }
            return;
        }

        // ── Polymorphic interface ────────────────────────────────────────────
        // ── @Polymorphic(useKey = true, inline = true): the sub-type's key in the value's own section
        if (Polymorphism.isKeySelected(type)) {
            result.put(key, keySelectedForm(value, type, keyPath));
            return;
        }

        if (isPolymorphicInterface(type)) {
            Polymorphic poly      = type.getAnnotation(Polymorphic.class);
            String      discValue = lookupRegisteredName(value.getClass(), type);

            if (poly.useKey()) {
                // Discriminator value becomes the YAML key; field name is dropped
                result.put(discValue, toMap(value, join(path, discValue)));
            } else if (poly.inline()) {
                // Discriminator at parent level, concrete fields nested under key
                result.put(poly.key(), discValue);
                result.put(key, toMap(value, keyPath));
            } else {
                // Standard: discriminator first, inside the nested map
                Map<String, Object> nested = new LinkedHashMap<>();
                nested.put(poly.key(), discValue);
                nested.putAll(toMap(value, keyPath));
                result.put(key, nested);
            }
            return;
        }

        result.put(key, serializeValue(value, component.getGenericType(), keyPath));
    }

    // -------------------------------------------------------------------------
    // Value serialization
    // -------------------------------------------------------------------------

    private Object serializeValue(Object value, Type genericType, String path) {
        if (value == null) return null;

        if (value instanceof Reference<?> ref) return ref.key();

        if (value instanceof Optional<?> optional) {
            Type inner = genericType instanceof ParameterizedType paramType
                    ? paramType.getActualTypeArguments()[0] : Object.class;
            return optional.map(present -> serializeValue(present, inner, path)).orElse(null);
        }

        // This serializer's own writers first, then the global ones
        for (CustomWriterRegistry registry : writerRegistries()) {
            Optional<Object> custom = registry.write(value, genericType, path,
                    (inner, innerType) -> serializeValue(inner, innerType, path));
            if (custom.isPresent()) return custom.get();
        }

        if (genericType instanceof ParameterizedType paramType) {
            Type[] typeArgs = paramType.getActualTypeArguments();
            Type   elemType = typeArgs.length > 0 ? typeArgs[0] : Object.class;
            if (value instanceof List<?> list) return serializeCollection(list, elemType, path);
            if (value instanceof Set<?> set)  return serializeCollection(new ArrayList<>(set), elemType, path);
            if (value instanceof Map<?, ?> map) return serializeMap(map, typeArgs, path);
        }

        if (value.getClass().isRecord())       return toMap(value, path);
        if (value instanceof Enum<?> e)        return fieldMapper.convertSnakeCaseToKebabCase(e.name());
        if (value instanceof LocalDate d)      return d.format(DATE_FORMATTER);
        if (value instanceof LocalDateTime dt) return dt.format(DATE_TIME_FORMATTER);
        if (value instanceof Instant instant)  return instant.toString();
        if (value instanceof Duration d)       return DurationFormat.format(d);
        if (value instanceof UUID || value instanceof URI || value instanceof Path) return value.toString();
        // SnakeYAML writes a BigDecimal without a fractional part as !!float '1': a whole one is written as an integer
        if (value instanceof BigDecimal decimal && decimal.scale() <= 0) return decimal.toBigInteger();
        // SnakeYAML reads an unquoted decimal as a double: one a double does not give back exactly (19.90, or more
        // digits than a double holds) is quoted, which the reader reads digit for digit
        if (value instanceof BigDecimal decimal && !decimal.equals(new BigDecimal(Double.toString(decimal.doubleValue())))) {
            return decimal.toPlainString();
        }

        return value;
    }

    /**
     * Serializes a {@code List} or (flattened) {@code Set}.
     *
     * <ul>
     *   <li>{@code @Polymorphic(useKey=true)} elements → map keyed by registered name</li>
     *   <li>{@code @Options(isKey=true)} record elements → {@code toMap()} already wraps each
     *       element as {@code {keyValue: {otherFields}}}; results are merged into one map</li>
     *   <li>Standard polymorphic elements → list with discriminator inside each entry</li>
     *   <li>Otherwise → plain list</li>
     * </ul>
     */
    private Object serializeCollection(List<?> elements, Type elementGenericType, String path) {
        if (elements.isEmpty()) return new ArrayList<>();

        Class<?> elementRawType = getRawClass(elementGenericType);

        // useKey polymorphic list → map { registeredName: { fields } }
        if (isPolymorphicWithUseKey(elementRawType)) {
            Map<String, Object> resultMap = new LinkedHashMap<>();
            for (Object elem : elements) {
                String name = lookupRegisteredName(elem.getClass(), elementRawType);
                resultMap.put(name, toMap(elem, join(path, name)));
            }
            return resultMap;
        }

        // isKey record list
        if (elementRawType.isRecord()) {
            RecordComponent keyComp = fieldMapper.findKeyComponent(elementRawType.getRecordComponents());
            if (keyComp != null) {
                if (keyComp.getType().isRecord()) {
                    // Complex key: toMap() flattens the key sub-record; serialize as a YAML list
                    List<Object> resultList = new ArrayList<>();
                    for (int i = 0; i < elements.size(); i++) {
                        resultList.add(toMap(elements.get(i), path + "[" + i + "]"));
                    }
                    return resultList;
                }
                // Simple key: toMap() returns { keyValue: { otherFields } }; merge into one map
                Map<String, Object> resultMap = new LinkedHashMap<>();
                for (Object elem : elements) {
                    resultMap.putAll(toMap(elem, path));
                }
                return resultMap;
            }
        }

        // Key-selected list → list of sections holding each sub-type's key
        if (Polymorphism.isKeySelected(elementRawType)) {
            List<Object> resultList = new ArrayList<>();
            for (int i = 0; i < elements.size(); i++) {
                resultList.add(keySelectedForm(elements.get(i), elementRawType, path + "[" + i + "]"));
            }
            return resultList;
        }

        // Standard polymorphic list → list with discriminator inside each entry
        if (isPolymorphicInterface(elementRawType)) {
            Polymorphic  poly       = elementRawType.getAnnotation(Polymorphic.class);
            List<Object> resultList = new ArrayList<>();
            for (int i = 0; i < elements.size(); i++) {
                Object elem = elements.get(i);
                Map<String, Object> entry = new LinkedHashMap<>();
                entry.put(poly.key(), lookupRegisteredName(elem.getClass(), elementRawType));
                entry.putAll(toMap(elem, path + "[" + i + "]"));
                resultList.add(entry);
            }
            return resultList;
        }

        List<Object> resultList = new ArrayList<>();
        for (int i = 0; i < elements.size(); i++) {
            resultList.add(serializeValue(elements.get(i), elementGenericType, path + "[" + i + "]"));
        }
        return resultList;
    }

    /**
     * Serializes a {@code Map}.
     *
     * <ul>
     *   <li>{@code @Polymorphic(useKey=true)} values → outer key is the discriminator,
     *       just write concrete fields (no extra discriminator key)</li>
     *   <li>{@code @Options(isKey=true)} record values → {@code toMap()} wraps as
     *       {@code {keyValue: {otherFields}}}; extract the value so the outer map key is kept</li>
     *   <li>Standard polymorphic values → discriminator inside each value map</li>
     *   <li>Otherwise → normal map</li>
     * </ul>
     */
    private Object serializeMap(Map<?, ?> map, Type[] typeArgs, String path) {
        Type     valueGenericType = typeArgs.length > 1 ? typeArgs[1] : Object.class;
        Class<?> valueRawType     = getRawClass(valueGenericType);

        Map<String, Object> result = new LinkedHashMap<>();

        // useKey map: outer key IS the discriminator — write concrete fields only
        if (isPolymorphicWithUseKey(valueRawType)) {
            for (Map.Entry<?, ?> e : map.entrySet()) {
                result.put(e.getKey().toString(),
                        e.getValue() != null ? toMap(e.getValue(), join(path, e.getKey().toString())) : null);
            }
            return result;
        }

        // isKey record values: toMap() wraps as { keyValue: { otherFields } };
        // the outer map key is already provided, so we extract the inner value
        if (valueRawType.isRecord()
                && fieldMapper.findKeyComponent(valueRawType.getRecordComponents()) != null) {
            for (Map.Entry<?, ?> e : map.entrySet()) {
                if (e.getValue() == null) { result.put(e.getKey().toString(), null); continue; }
                Map<String, Object> wrapped = toMap(e.getValue(), path);
                result.put(e.getKey().toString(), wrapped.values().iterator().next());
            }
            return result;
        }

        // Key-selected map values: each value is a section holding its sub-type's key
        if (Polymorphism.isKeySelected(valueRawType)) {
            for (Map.Entry<?, ?> e : map.entrySet()) {
                String entryPath = join(path, e.getKey().toString());
                result.put(e.getKey().toString(),
                        e.getValue() != null ? keySelectedForm(e.getValue(), valueRawType, entryPath) : null);
            }
            return result;
        }

        // Standard polymorphic map values: discriminator inside each value
        if (isPolymorphicInterface(valueRawType)) {
            Polymorphic poly = valueRawType.getAnnotation(Polymorphic.class);
            for (Map.Entry<?, ?> e : map.entrySet()) {
                if (e.getValue() == null) { result.put(e.getKey().toString(), null); continue; }
                Map<String, Object> valueMap = new LinkedHashMap<>();
                valueMap.put(poly.key(), lookupRegisteredName(e.getValue().getClass(), valueRawType));
                valueMap.putAll(toMap(e.getValue(), join(path, e.getKey().toString())));
                result.put(e.getKey().toString(), valueMap);
            }
            return result;
        }

        for (Map.Entry<?, ?> e : map.entrySet()) {
            result.put(e.getKey().toString(),
                    serializeValue(e.getValue(), valueGenericType, join(path, e.getKey().toString())));
        }
        return result;
    }

    // -------------------------------------------------------------------------
    // Polymorphic registry reverse-lookup
    // -------------------------------------------------------------------------

    @SuppressWarnings("unchecked")
    private String lookupRegisteredName(Class<?> concreteClass, Class<?> polymorphicInterface) {
        Class<Loadable> type = (Class<Loadable>) polymorphicInterface;
        PolymorphicRegistry<Loadable> registry = polymorphics != null
                ? polymorphics.find(type).orElseGet(() -> PolymorphicRegistries.global().get(type))
                : PolymorphicRegistries.global().get(type);

        for (String name : registry.availableNames()) {
            if (registry.get(name).filter(c -> c == concreteClass).isPresent()) {
                return name;
            }
        }
        throw new StructuraWriterException(
                "No registered name for '" + concreteClass.getName() +
                "' in polymorphic registry of '" + polymorphicInterface.getName() + "'. " +
                "Register it via PolymorphicRegistry.get(" + polymorphicInterface.getSimpleName() +
                ".class).register(\"name\", " + concreteClass.getSimpleName() + ".class)"
        );
    }

    // -------------------------------------------------------------------------
    // Helpers
    // -------------------------------------------------------------------------

    private List<CustomWriterRegistry> writerRegistries() {
        CustomWriterRegistry global = CustomWriterRegistry.getInstance();
        return writers == null || writers == global ? List.of(global) : List.of(writers, global);
    }

    private static String join(String path, String key) {
        return path.isEmpty() ? key : path + "." + key;
    }

    private boolean isPolymorphicInterface(Class<?> type) {
        return type.isInterface()
                && Loadable.class.isAssignableFrom(type)
                && type.isAnnotationPresent(Polymorphic.class);
    }

    private boolean isPolymorphicWithUseKey(Class<?> type) {
        return isPolymorphicInterface(type) && Polymorphism.isKeyDiscriminated(type);
    }

    /**
     * The form of a {@code @Polymorphic(useKey = true, inline = true)} value, symmetric to the reader:
     * a sub-type with a component named like its key writes its own section ({@code {choice: [a], initial: a}});
     * any other writes its key, then its value under it — the single value of its only component when that
     * value is not a section ({@code toggle: view.chat}), its section otherwise ({@code select: {tab: chat}}).
     */
    private Map<String, Object> keySelectedForm(Object value, Class<?> polymorphicInterface, String path) {
        String name = lookupRegisteredName(value.getClass(), polymorphicInterface);
        RecordComponent[] components = value.getClass().getRecordComponents();

        boolean readsWholeNode = Arrays.stream(components).anyMatch(component -> FieldMapper.keyOf(component).equals(name));
        if (readsWholeNode) {
            return toMap(value, path);
        }

        String valuePath = join(path, name);
        Map<String, Object> fields = toMap(value, valuePath);
        Object form = fields;
        if (components.length == 1 && !isInline(value.getClass(), 0) && fields.size() == 1) {
            Object single = fields.values().iterator().next();
            if (single != null && !(single instanceof Map<?, ?>)) {
                form = single;
            }
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put(name, form);
        return result;
    }

    private static boolean isInline(Class<?> recordClass, int index) {
        Options options = recordClass.getDeclaredConstructors()[0].getParameters()[index].getAnnotation(Options.class);
        return options != null && options.inline();
    }

    private Class<?> getRawClass(Type type) {
        // A type variable is written as its bound: S of Menu<S extends Surface> as a Surface
        try {
            return TypeToken.rawTypeOf(type);
        } catch (StructuraException e) {
            return Object.class;
        }
    }

    private Object readField(RecordComponent component, Object obj) {
        try {
            return component.getAccessor().invoke(obj);
        } catch (ReflectiveOperationException e) {
            throw new StructuraWriterException("Cannot read field: " + component.getName(), e);
        }
    }

    private int findComponentIndex(RecordComponent[] components, RecordComponent target) {
        for (int i = 0; i < components.length; i++) {
            if (components[i].getName().equals(target.getName())) return i;
        }
        return -1;
    }

    /**
     * Serializes all constants of a configurable enum to a block-style YAML string.
     *
     * @param enumClass the class of the enum
     * @param <E> the type of the enum
     * @return its YAML text
     */
    public <E extends Enum<E> & Loadable> String toYamlEnum(Class<E> enumClass) {
        return toYamlEnum(enumClass, false);
    }

    /**
     * Serializes all constants of a configurable enum to a block-style YAML string,
     * filling any {@code null} field from its {@code @Default*} annotation. Enum
     * counterpart of {@code saveDefault} — produces a complete default template.
     *
     * @param enumClass the class of the enum
     * @param <E> the type of the enum
     * @return its YAML text
     */
    public <E extends Enum<E> & Loadable> String toYamlEnumDefault(Class<E> enumClass) {
        return toYamlEnum(enumClass, true);
    }

    private <E extends Enum<E> & Loadable> String toYamlEnum(Class<E> enumClass, boolean applyDefaults) {
        Objects.requireNonNull(enumClass, "enumClass cannot be null");
        if (!enumClass.isEnum()) {
            throw new StructuraWriterException("Cannot serialize non-enum type: " + enumClass.getName());
        }

        Map<String, Object> result = new LinkedHashMap<>();
        for (E constant : enumClass.getEnumConstants()) {
            String key = fieldMapper.convertSnakeCaseToKebabCase(constant.name());
            result.put(key, toEnumFieldsMap(constant, applyDefaults));
        }
        return dump(result);
    }

    private Map<String, Object> toEnumFieldsMap(Enum<?> constant, boolean applyDefaults) {
        Map<String, Object> result = new LinkedHashMap<>();
        for (Field field : constant.getClass().getDeclaredFields()) {
            if (field.isSynthetic() || field.isEnumConstant() || Modifier.isStatic(field.getModifiers())) {
                continue;
            }

            try {
                field.setAccessible(true);
                Object value = field.get(constant);
                String key = fieldMapper.getFieldNameFromField(field);
                if (value == null && applyDefaults) {
                    value = DefaultInstanceFactory.annotatedDefault(field.getType(), field.getGenericType(),
                            List.of(field.getAnnotations()),
                            join(fieldMapper.convertSnakeCaseToKebabCase(constant.name()), key));
                }
                Options options = field.getAnnotation(Options.class);
                if (value == null && options != null && options.optional()) {
                    continue;
                }
                result.put(key, serializeValue(value, field.getGenericType(),
                        join(fieldMapper.convertSnakeCaseToKebabCase(constant.name()), key)));
            } catch (IllegalAccessException e) {
                throw new StructuraWriterException(
                        "Cannot read enum field: " + field.getName() + " of constant: " + constant.name(), e);
            }
        }
        return result;
    }
}
