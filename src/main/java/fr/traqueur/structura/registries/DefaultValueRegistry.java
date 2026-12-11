package fr.traqueur.structura.registries;

import fr.traqueur.structura.annotations.defaults.*;
import fr.traqueur.structura.exceptions.StructuraException;
import fr.traqueur.structura.references.ReferenceRegistry;
import fr.traqueur.structura.references.Reference;

import java.lang.annotation.Annotation;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;

/**
 * DefaultValueRegistry is a singleton class that manages default value handlers for various parameter types.
 * It allows the registration of handlers that can extract default values from annotations applied to parameters.
 * This is particularly useful for frameworks that need to provide default values based on annotations.
 */
public class DefaultValueRegistry {

    /**
     * Singleton instance of DefaultValueRegistry.
     * This is used to ensure that there is only one instance of the registry throughout the application.
     */
    private static DefaultValueRegistry INSTANCE;

    /**
     * Singleton instance of DefaultValueRegistry.
     * This ensures that there is only one instance of the registry throughout the application.
     *
     * @return The singleton instance of DefaultValueRegistry.
     */
    public static DefaultValueRegistry getInstance() {
        if (INSTANCE == null) {
            INSTANCE = new DefaultValueRegistry();
        }
        return INSTANCE;
    }

    /**
     * A registry that maps parameter types to their default value handlers.
     * Each handler is a function that takes an annotation and returns the default value for that type.
     */
    private final Map<Class<?>, Map<Class<? extends Annotation>, Function<Annotation, Object>>> handlers = new ConcurrentHashMap<>();

    /**
     * Private constructor to enforce singleton pattern.
     * Initializes the registry with default handlers for common types.
     */
    private DefaultValueRegistry() {
        registerDefaultHandlers();
    }

    /**
     * Registers a handler for a specific type and annotation.
     * This allows the registry to extract default values from annotations
     * for parameters of the specified type.
     *
     * @param targetType The type of the parameter for which to register the handler.
     * @param annotationType The annotation type that will be used to extract the default value.
     * @param valueExtractor A function that extracts the default value from the annotation.
     *                       It should take an instance of the annotation and return the default value.
     * @param <T> The type of the default value to be extracted.
     * @param <A> The type of the annotation that contains the default value.
     */
    public <T, A extends Annotation> void register(Class<T> targetType, Class<A> annotationType, Function<A, T> valueExtractor) {
        handlers.computeIfAbsent(targetType, k -> new ConcurrentHashMap<>())
                .put(annotationType, (Function<Annotation, Object>) valueExtractor);
    }

    /**
     * Retrieves the default value for a given parameter based on its type and annotations.
     * It checks the registered handlers for the parameter's type and applies the appropriate handler
     * for each annotation present on the parameter.
     *
     * @param type The type of the parameter for which to retrieve the default value.
     * @param annotations The list of annotations presents on the parameter.
     * @return The default value if found, otherwise null. For {@link Default @Default}, its text, which the
     *         caller converts to {@code type} as a value of the document (see {@link #isTextDefault(List)}).
     */
    public Object getDefaultValue(Class<?> type, List<Annotation> annotations) {
        for (Annotation annotation : annotations) {
            if (annotation instanceof Default text) {
                return text.value(); // converted by the reader, as a value of the document
            }
        }
        Map<Class<? extends Annotation>, Function<Annotation, Object>> typeHandlers = handlers.get(type);
        checkDefaultEmpty(type, annotations, typeHandlers);
        if (typeHandlers == null) {
            return null;
        }

        for (Annotation annotation : annotations) {
            Function<Annotation, Object> handler = typeHandlers.get(annotation.annotationType());
            if (handler != null) {
                Object value = handler.apply(annotation);
                if (value != null) {
                    return value;
                }
            }
        }
        return null;
    }

    /**
     * Whether the default of a component is the text of a {@link Default @Default}, still to be converted to
     * the component's type.
     *
     * @param annotations the annotations of the component
     * @return true when one of them is {@code @Default}
     */
    public static boolean isTextDefault(List<Annotation> annotations) {
        return annotations.stream().anyMatch(annotation -> annotation instanceof Default);
    }

    /**
     * {@code @DefaultEmpty} only makes sense on a collection or a map: anywhere else it is a mistake, not a
     * value to ignore.
     */
    private static void checkDefaultEmpty(Class<?> type, List<Annotation> annotations,
                                          Map<Class<? extends Annotation>, Function<Annotation, Object>> typeHandlers) {
        boolean defaultEmpty = annotations.stream().anyMatch(annotation -> annotation instanceof DefaultEmpty);
        if (defaultEmpty && (typeHandlers == null || !typeHandlers.containsKey(DefaultEmpty.class))) {
            throw new StructuraException(defaultEmptyMisuse(type));
        }
    }

    /**
     * The message of a {@code @DefaultEmpty} on a type it does not apply to.
     *
     * @param type the type annotated
     * @return the message
     */
    public static String defaultEmptyMisuse(Class<?> type) {
        return "@DefaultEmpty applies to a List, Set, Collection or Map, not " + type.getSimpleName();
    }

    /**
     * Registers default handlers for common types and their corresponding default value annotations.
     * This method is called during the initialization of the registry.
     */
    private void registerDefaultHandlers() {
        register(boolean.class, DefaultBool.class, DefaultBool::value);
        register(Boolean.class, DefaultBool.class, DefaultBool::value);
        register(String.class, DefaultString.class, DefaultString::value);
        register(long.class, DefaultLong.class, DefaultLong::value);
        register(Long.class, DefaultLong.class, DefaultLong::value);
        register(int.class, DefaultInt.class, DefaultInt::value);
        register(Integer.class, DefaultInt.class, DefaultInt::value);
        register(double.class, DefaultDouble.class, DefaultDouble::value);
        register(Double.class, DefaultDouble.class, DefaultDouble::value);
        // @DefaultEmpty: an absent collection or map is empty, and immutable
        register(List.class, DefaultEmpty.class, annotation -> List.of());
        register(Collection.class, DefaultEmpty.class, annotation -> List.of());
        register(Set.class, DefaultEmpty.class, annotation -> Set.of());
        register(Map.class, DefaultEmpty.class, annotation -> Map.of());
        register(Reference.class, DefaultReference.class, annotation -> ReferenceRegistry.getInstance().resolve(annotation.key(), annotation.type()));
    }


}
