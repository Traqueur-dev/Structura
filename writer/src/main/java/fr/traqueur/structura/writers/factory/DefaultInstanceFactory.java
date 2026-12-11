package fr.traqueur.structura.writers.factory;

import fr.traqueur.structura.annotations.Options;
import fr.traqueur.structura.api.Loadable;
import fr.traqueur.structura.conversion.ValueConverter;
import fr.traqueur.structura.factory.RecordInstanceFactory;
import fr.traqueur.structura.mapping.FieldMapper;
import fr.traqueur.structura.registries.DefaultValueRegistry;
import fr.traqueur.structura.writers.exceptions.StructuraWriterException;

import java.lang.annotation.Annotation;
import java.lang.reflect.Constructor;
import java.lang.reflect.Parameter;
import java.lang.reflect.RecordComponent;
import java.lang.reflect.Type;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.time.Duration;
import java.util.*;

/**
 * Creates a default instance of a {@link Loadable} record by resolving
 * values from {@code @Default*} annotations and Java zero-values.
 *
 * @deprecated internal to Structura, not part of its API: it moves to {@code fr.traqueur.structura.writer.internal}
 *             in 3.0, where it can no longer be used. Go through {@link fr.traqueur.structura.api.Structura}.
 */
@Deprecated(since = "2.12.0", forRemoval = true)
public class DefaultInstanceFactory {

    /** Creates a factory. */
    public DefaultInstanceFactory() {}

    /**
     * Instantiates {@code configClass} with default values.
     * Resolution order: {@code @Default*} annotations → nested records → empty collections → zero-values.
     *
     * @param configClass the record to instantiate
     * @param <T> the type of the record
     * @return an instance holding the default value of every component
     * @throws StructuraWriterException if the class is not a record or instantiation fails
     */
    public <T extends Loadable> T createDefault(Class<T> configClass) {
        if (configClass == null || !configClass.isRecord()) {
            throw new StructuraWriterException(
                    (configClass == null ? "null" : configClass.getName()) + " is not a record type.");
        }

        RecordComponent[] components = configClass.getRecordComponents();
        Constructor<?> constructor = configClass.getDeclaredConstructors()[0];
        Parameter[] parameters = constructor.getParameters();
        Object[] args = new Object[components.length];

        for (int i = 0; i < components.length; i++) {
            args[i] = resolveDefault(components[i], parameters[i]);
        }

        try {
            constructor.setAccessible(true);
            return configClass.cast(constructor.newInstance(args));
        } catch (ReflectiveOperationException e) {
            throw new StructuraWriterException("Failed to create default instance of " + configClass.getName(), e);
        }
    }

    /**
     * The default value given by a {@code @Default*} annotation, the text of {@code @Default} converted to the
     * type as the reader does.
     *
     * @param type        the type of the component or field
     * @param genericType the same, with its type arguments
     * @param annotations its annotations
     * @param path        where it is, for the error when the text does not fit the type
     * @return the default value, or null when no annotation gives one
     */
    public static Object annotatedDefault(Class<?> type, Type genericType, List<Annotation> annotations, String path) {
        Object value = DefaultValueRegistry.getInstance().getDefaultValue(type, annotations);
        if (value == null || !DefaultValueRegistry.isTextDefault(annotations)) {
            return value;
        }
        return TextConverter.INSTANCE.convert(value, genericType, type, path);
    }

    /** The reader's conversion, built once: a {@code @Default} text is read as a value of the document. */
    private static final class TextConverter {
        private static final ValueConverter INSTANCE = create();

        private static ValueConverter create() {
            RecordInstanceFactory records = new RecordInstanceFactory(new FieldMapper());
            ValueConverter converter = new ValueConverter(records);
            records.setValueConverter(converter);
            return converter;
        }
    }

    private Object resolveDefault(RecordComponent component, Parameter parameter) {
        Class<?> type = component.getType();
        List<Annotation> annotations = Arrays.asList(parameter.getAnnotations());

        Object registryDefault = annotatedDefault(type, component.getGenericType(), annotations,
                FieldMapper.keyOf(component));
        if (registryDefault != null) return registryDefault;

        if (type.isRecord() && Loadable.class.isAssignableFrom(type)) {
            @SuppressWarnings("unchecked")
            Class<? extends Loadable> nested = (Class<? extends Loadable>) type;
            return createDefault(nested);
        }

        if (List.class.isAssignableFrom(type) || type == Collection.class) return new ArrayList<>();
        if (Set.class.isAssignableFrom(type))  return new HashSet<>();
        if (Map.class.isAssignableFrom(type))  return new LinkedHashMap<>();

        if (type == int.class     || type == Integer.class)   return 0;
        if (type == long.class    || type == Long.class)      return 0L;
        if (type == double.class  || type == Double.class)    return 0.0;
        if (type == float.class   || type == Float.class)     return 0.0f;
        if (type == boolean.class || type == Boolean.class)   return false;
        if (type == byte.class    || type == Byte.class)      return (byte) 0;
        if (type == short.class   || type == Short.class)     return (short) 0;
        if (type == char.class    || type == Character.class) return '\0';
        if (type == BigDecimal.class) return BigDecimal.ZERO;
        if (type == BigInteger.class) return BigInteger.ZERO;
        if (type == Duration.class)   return Duration.ZERO;

        Options options = parameter.getAnnotation(Options.class);
        if (type == Optional.class) return Optional.empty();
        if (options != null && options.optional()) return null;

        if (type == String.class) return "";

        return null;
    }
}
