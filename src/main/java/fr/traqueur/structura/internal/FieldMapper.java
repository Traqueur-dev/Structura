package fr.traqueur.structura.internal;

import fr.traqueur.structura.annotations.Options;
import fr.traqueur.structura.annotations.defaults.DefaultEmpty;
import fr.traqueur.structura.exceptions.StructuraException;
import fr.traqueur.structura.registries.DefaultValueRegistry;

import java.lang.reflect.AnnotatedElement;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Parameter;
import java.lang.reflect.RecordComponent;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * FieldMapper handles field name mapping and key logic.
 * It manages camelCase ↔ kebab-case conversion and @Options annotation processing.
 */
public class FieldMapper {

    // Pre-compiled patterns for better performance
    private static final Pattern CAMEL_CASE_PATTERN = Pattern.compile("([a-z])([A-Z])");
    private static final Pattern SNAKE_CASE_PATTERN = Pattern.compile("([A-Za-z0-9])_([A-Za-z0-9])");
    private static final String KEBAB_CASE_REPLACEMENT = "$1-$2";

    // Cache for conversion results (thread-safe)
    private static final Map<String, String> CONVERSION_CACHE = new ConcurrentHashMap<>();

    /**
     * Constructor for FieldMapper.
     */
    public FieldMapper() {
    }

    /**
     * Gets the effective field name based on parameter and annotations.
     *
     * @param parameter the constructor parameter
     * @param defaultName the default name (parameter name)
     * @return the effective name to use for YAML mapping
     */
    public String getEffectiveFieldName(Parameter parameter, String defaultName) {
        return getEffectiveName(parameter, defaultName);
    }

    /**
     * Gets the effective field name based on Field and annotations.
     * Used primarily for enums.
     *
     * @param field the field
     * @return the effective name for YAML mapping
     */
    public String getFieldNameFromField(Field field) {
        return getEffectiveName(field, field.getName());
    }

    /**
     * The key a record component is read from: {@code @Options(name = "...")} when given,
     * otherwise its name converted to kebab-case by {@link #toKebabCase(String)}.
     *
     * @param component the record component
     * @return its key in the document
     */
    public static String keyOf(RecordComponent component) {
        Options options = component.getAnnotation(Options.class);
        if (options != null && !options.name().trim().isEmpty()) {
            return options.name().trim();
        }
        return toKebabCase(component.getName());
    }

    /**
     * Converts a camelCase name to kebab-case, the rule every key of a document follows:
     * a hyphen goes between a lowercase letter and the uppercase letter that follows it,
     * then the whole name is lowercased. Nothing else splits a name — not a digit, not a run of
     * capitals:
     * <pre>
     * maxItems     → max-items
     * httpURL      → http-url
     * HTTPServer   → httpserver
     * myHTTPServer → my-httpserver
     * level2Cap    → level2cap
     * level2cap    → level2cap
     * max_items    → max_items
     * </pre>
     *
     * @param camelCase the camelCase string
     * @return the kebab-case string
     */
    public static String toKebabCase(String camelCase) {
        return CONVERSION_CACHE.computeIfAbsent("camel:" + camelCase, key -> {
            String actual = key.substring(6); // Remove "camel:" prefix
            Matcher matcher = CAMEL_CASE_PATTERN.matcher(actual);
            return matcher.replaceAll(KEBAB_CASE_REPLACEMENT).toLowerCase();
        });
    }

    /**
     * Extracts the custom name from the @Options annotation if present.
     *
     * @param element the annotated element (Parameter or Field)
     * @return the custom name or null if not specified
     */
    private <T extends AnnotatedElement> String extractCustomName(T element) {
        if (element.isAnnotationPresent(Options.class)) {
            Options options = element.getAnnotation(Options.class);
            String customName = options.name().trim();
            if (!customName.isEmpty()) {
                return customName;
            }
        }
        return null;
    }

    /**
     * Gets the effective name for an annotated element, considering @Options annotation.
     *
     * @param element the annotated element (Parameter or Field)
     * @param defaultName the default name to use if no custom name is specified
     * @return the effective name (custom or converted to kebab-case)
     */
    private String getEffectiveName(AnnotatedElement element, String defaultName) {
        String customName = extractCustomName(element);
        return customName != null ? customName : convertCamelCaseToKebabCase(defaultName);
    }

    /**
     * The key an enum constant is read from: its name, snake_case converted to kebab-case.
     * <pre>
     * MYSQL_DATABASE → mysql-database
     * </pre>
     *
     * @param constant the enum constant
     * @return its key in the document
     */
    public static String keyOf(Enum<?> constant) {
        return new FieldMapper().convertSnakeCaseToKebabCase(constant.name());
    }

    /**
     * Converts a snake_case name to kebab-case.
     * Example: MYSQL_DATABASE -> mysql-database
     *
     * <p>This method uses a cache to avoid redundant conversions.</p>
     *
     * @param snakeCase the snake_case string
     * @return the kebab-case string
     */
    public String convertSnakeCaseToKebabCase(String snakeCase) {
        return CONVERSION_CACHE.computeIfAbsent("snake:" + snakeCase, key -> {
            String actual = key.substring(6); // Remove "snake:" prefix
            Matcher matcher = SNAKE_CASE_PATTERN.matcher(actual);
            return matcher.replaceAll(KEBAB_CASE_REPLACEMENT).toLowerCase();
        });
    }

    /**
     * Converts a camelCase name to kebab-case.
     * Example: databaseUrl -> database-url
     *
     * <p>This method uses a cache to avoid redundant conversions.</p>
     *
     * @param camelCase the camelCase string
     * @return the kebab-case string
     */
    public String convertCamelCaseToKebabCase(String camelCase) {
        return toKebabCase(camelCase);
    }

    /**
     * Finds the component marked as key (@Options(isKey = true)) in a record.
     *
     * @param components the record components
     * @return the key component or null if none
     */
    public RecordComponent findKeyComponent(RecordComponent[] components) {
        return Arrays.stream(components)
                .filter(this::isKeyComponent)
                .findFirst()
                .orElse(null);
    }

    /**
     * Determines if key mapping is simple (single key with primitive type).
     *
     * @param data the YAML data
     * @param keyComponent the key component
     * @return true if it's simple mapping
     */
    public boolean isSimpleKeyMapping(Map<String, Object> data, RecordComponent keyComponent) {
        return data.size() == 1 && !isComplexType(keyComponent.getType());
    }

    /**
     * The canonical constructor of a record: the one whose parameters are its components. A record may
     * declare other constructors, and the JVM gives them all in no particular order.
     *
     * @param recordClass the record class
     * @return its canonical constructor
     * @throws StructuraException if the class is not a record
     */
    public static Constructor<?> canonicalConstructor(Class<?> recordClass) {
        if (!recordClass.isRecord()) {
            throw new StructuraException("Class " + recordClass.getName() + " is not a record type");
        }
        Class<?>[] types = Arrays.stream(recordClass.getRecordComponents())
                .map(RecordComponent::getType)
                .toArray(Class<?>[]::new);
        try {
            return recordClass.getDeclaredConstructor(types);
        } catch (NoSuchMethodException e) {
            throw new StructuraException("Unable to find the canonical constructor of " + recordClass.getName(), e);
        }
    }

    /**
     * Gets all field names of a record for complex key mapping.
     *
     * @param recordClass the record class
     * @return the set of field names in kebab-case
     */
    public Set<String> getRecordFieldNames(Class<?> recordClass) {
        if (!recordClass.isRecord()) {
            return Collections.emptySet();
        }

        RecordComponent[] components = recordClass.getRecordComponents();
        Set<String> fieldNames = new HashSet<>();

        for (int i = 0; i < components.length; i++) {
            RecordComponent component = components[i];
            try {
                Parameter parameter = getConstructorParameter(recordClass, component.getName(), i);
                String fieldName = getEffectiveFieldName(parameter, component.getName());
                fieldNames.add(fieldName);
            } catch (Exception e) {
                fieldNames.add(convertCamelCaseToKebabCase(component.getName()));
            }
        }

        return fieldNames;
    }

    /**
     * Navigates through YAML data structure to get a value by its path.
     *
     * @param data the YAML data map
     * @param path the path to the value (e.g., "database.connection.host")
     * @return the found value or null
     */
    public Object getValueFromPath(Map<String, Object> data, String path) {
        String[] pathParts = path.split("\\.");
        Object current = data;

        for (String part : pathParts) {
            if (current instanceof Map<?, ?> map) {
                @SuppressWarnings("unchecked")
                Map<String, Object> stringMap = (Map<String, Object>) map;
                current = stringMap.get(part);
                if (current == null) {
                    return null;
                }
            } else {
                return null;
            }
        }

        return current;
    }

    /**
     * Gets the default value for a given parameter.
     *
     * @param parameter the constructor parameter
     * @param path the complete field path (for error messages)
     * @return the default value or null
     * @throws StructuraException if the field is required but missing
     */
    public Object getDefaultValue(Parameter parameter, String path) {
        return getDefaultValue(parameter, path, path.substring(path.lastIndexOf('.') + 1));
    }

    /**
     * Gets the default value for a given parameter.
     *
     * @param parameter the constructor parameter
     * @param path the complete path of the key in the document
     * @param key the key itself, as written in the document
     * @return the default value or null
     * @throws StructuraException of kind MISSING if the field is required but missing
     */
    public Object getDefaultValue(Parameter parameter, String path, String key) {
        Object defaultValue;
        try {
            defaultValue = DefaultValueRegistry.getInstance()
                    .getDefaultValue(parameter.getType(), List.of(parameter.getAnnotations()));
        } catch (StructuraException e) {
            throw e.atPath(path);
        }

        if (defaultValue == null && !isOptional(parameter)) {
            throw new StructuraException(StructuraException.Kind.MISSING,
                    "'" + key + "' is required but not provided", path);
        }

        return defaultValue;
    }

    /**
     * Refuses a {@code @DefaultEmpty} on a component that is not a {@code List}, {@code Set},
     * {@code Collection} or {@code Map}, whether or not its key is present: the declaration is wrong.
     *
     * @param parameter the constructor parameter
     * @param componentName the name of the record component, for the error
     * @param path the path of the component in the document, for the error
     * @throws StructuraException if the annotation is misplaced
     */
    public void checkDefaultEmpty(Parameter parameter, String componentName, String path) {
        if (!parameter.isAnnotationPresent(DefaultEmpty.class)) {
            return;
        }
        Class<?> type = parameter.getType();
        if (type != List.class && type != Set.class && type != Collection.class && type != Map.class) {
            String owner = parameter.getDeclaringExecutable().getDeclaringClass().getSimpleName();
            throw new StructuraException(StructuraException.Kind.OTHER,
                    "@DefaultEmpty on " + owner + "." + componentName + ": "
                            + DefaultValueRegistry.defaultEmptyMisuse(type), path);
        }
    }

    /**
     * Checks if a parameter is optional: {@code @Options(optional = true)}, or declared as {@code Optional<T>}.
     *
     * @param parameter the parameter to check
     * @return true if the parameter is optional
     */
    public boolean isOptional(Parameter parameter) {
        return parameter.getType() == java.util.Optional.class
                || (parameter.isAnnotationPresent(Options.class) && parameter.getAnnotation(Options.class).optional());
    }

    /**
     * Builds a complete path from a prefix and field name.
     *
     * @param prefix the prefix (can be empty)
     * @param fieldName the field name
     * @return the complete path
     */
    public String buildPath(String prefix, String fieldName) {
        return prefix.isEmpty() ? fieldName : prefix + "." + fieldName;
    }

    /**
     * Checks if a component is marked as key.
     */
    private boolean isKeyComponent(RecordComponent component) {
        return component.isAnnotationPresent(Options.class) &&
                component.getAnnotation(Options.class).isKey();
    }

    /**
     * Checks if a type is complex (record).
     */
    private boolean isComplexType(Class<?> type) {
        return type.isRecord();
    }

    /**
     * Gets a constructor parameter by index.
     */
    private Parameter getConstructorParameter(Class<?> recordClass, String componentName, int index) {
        try {
            return canonicalConstructor(recordClass).getParameters()[index];
        } catch (Exception e) {
            throw new StructuraException("Unable to find parameter for component: " + componentName, e);
        }
    }
}