package fr.traqueur.structura.registries;

import fr.traqueur.structura.api.Loadable;
import fr.traqueur.structura.exceptions.StructuraException;

import java.lang.reflect.Modifier;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/**
 * A set of {@link PolymorphicRegistry polymorphic registries}, one per polymorphic interface.
 *
 * <p>The static {@link PolymorphicRegistry#create} and {@link PolymorphicRegistry#get} work on the
 * {@link #global() global} set. A processor can be given its own set, so that two plugins of the same
 * server, or two tests running in parallel, do not share their sub-types:</p>
 * <pre>
 * PolymorphicRegistries types = PolymorphicRegistries.create();
 * types.register(Reward.class, registry -&gt; registry.register("money", MoneyReward.class));
 *
 * StructuraProcessor processor = Structura.builder().polymorphics(types).build();
 * </pre>
 * <p>A processor looks an interface up in its own set first, then in the global one.</p>
 *
 * <p><b>Sealed interfaces need no registration.</b> When the global set has no registry for a sealed
 * interface, it builds one from its {@code permits} clause: each permitted sub-type under its
 * {@link fr.traqueur.structura.annotations.TypeName @TypeName}, or else its simple name in lowercase, and
 * the sub-types of a sealed sub-interface as well. A registry created explicitly, in the global set or in
 * a processor's own, always wins over it.</p>
 * <pre>
 * &#64;Polymorphic(key = "type")
 * public sealed interface Storage extends Loadable permits Local, S3 {}
 * public record Local(String path) implements Storage {}      // type: local
 * public record S3(String bucket) implements Storage {}       // type: s3
 * </pre>
 */
public final class PolymorphicRegistries {

    private static final PolymorphicRegistries GLOBAL = new PolymorphicRegistries(PolymorphicRegistry.globalRegistries());

    /** The registries built from the {@code permits} clause of sealed interfaces, kept apart so that an
     * explicit registration made later still wins. */
    private static final Map<Class<?>, PolymorphicRegistry<?>> SEALED = new ConcurrentHashMap<>();

    private final Map<Class<? extends Loadable>, PolymorphicRegistry<?>> registries;

    private PolymorphicRegistries(Map<Class<? extends Loadable>, PolymorphicRegistry<?>> registries) {
        this.registries = registries;
    }

    /**
     * {@return a new, empty set of registries}
     */
    public static PolymorphicRegistries create() {
        return new PolymorphicRegistries(new ConcurrentHashMap<>());
    }

    /**
     * {@return the global set, used by {@link PolymorphicRegistry#create} and {@link PolymorphicRegistry#get}}
     */
    public static PolymorphicRegistries global() {
        return GLOBAL;
    }

    /**
     * Creates the registry of a polymorphic interface in this set.
     *
     * @param clazz        the polymorphic interface
     * @param configurator registers the sub-types
     * @param <T>          the polymorphic interface type
     * @throws StructuraException if a registry already exists for the interface in this set
     */
    public <T extends Loadable> void register(Class<T> clazz, Consumer<PolymorphicRegistry<T>> configurator) {
        if (clazz == null) {
            throw new StructuraException("Cannot create registry for null class.");
        }
        if (configurator == null) {
            throw new StructuraException("Cannot create registry for null configurator.");
        }
        if (registries.containsKey(clazz)) {
            throw alreadyExists(clazz);
        }
        PolymorphicRegistry<T> registry = new PolymorphicRegistry<>();
        configurator.accept(registry);
        if (registries.putIfAbsent(clazz, registry) != null) {
            throw alreadyExists(clazz);
        }
    }

    /**
     * Builds the registry of a sealed interface from its {@code permits} clause, descending into its
     * sealed sub-interfaces.
     */
    private static PolymorphicRegistry<?> fromPermittedSubclasses(Class<?> sealed) {
        PolymorphicRegistry<Loadable> registry = new PolymorphicRegistry<>();
        addPermitted(sealed, sealed, registry);
        return registry;
    }

    @SuppressWarnings("unchecked")
    private static void addPermitted(Class<?> root, Class<?> type, PolymorphicRegistry<Loadable> registry) {
        for (Class<?> sub : type.getPermittedSubclasses()) {
            if (sub.isSealed()) {
                addPermitted(root, sub, registry);
            } else if (sub.isInterface() || Modifier.isAbstract(sub.getModifiers())) {
                throw new StructuraException(sub.getSimpleName() + " is a non-sealed sub-type of the sealed "
                        + root.getSimpleName() + ": its implementations cannot be listed. Register the "
                        + "sub-types of " + root.getSimpleName() + " with PolymorphicRegistry.create().");
            } else {
                registry.register((Class<? extends Loadable>) sub);
            }
        }
    }

    private static StructuraException alreadyExists(Class<?> clazz) {
        return new StructuraException("Registry already exists for " + clazz.getSimpleName() +
                ". Use get() to retrieve it or unregister() first.");
    }

    /**
     * Looks up the registry of a polymorphic interface. In the global set, a sealed interface with no
     * registry gets the one built from its {@code permits} clause.
     *
     * @param clazz the polymorphic interface
     * @param <T>   the polymorphic interface type
     * @return its registry in this set, if any
     * @throws StructuraException if the sub-types of a sealed interface cannot be listed (a non-sealed
     *                            sub-interface) or two of them share a name
     */
    public <T extends Loadable> Optional<PolymorphicRegistry<T>> find(Class<T> clazz) {
        if (clazz == null) {
            return Optional.empty();
        }
        PolymorphicRegistry<?> registry = registries.get(clazz);
        if (registry == null && this == GLOBAL && clazz.isSealed()) {
            registry = SEALED.computeIfAbsent(clazz, PolymorphicRegistries::fromPermittedSubclasses);
        }
        @SuppressWarnings("unchecked")
        PolymorphicRegistry<T> typed = (PolymorphicRegistry<T>) registry;
        return Optional.ofNullable(typed);
    }

    /**
     * Returns the registry of a polymorphic interface, which must exist.
     *
     * @param clazz the polymorphic interface
     * @param <T>   the polymorphic interface type
     * @return its registry in this set
     * @throws StructuraException if there is none
     */
    public <T extends Loadable> PolymorphicRegistry<T> get(Class<T> clazz) {
        if (clazz == null) {
            throw new StructuraException("Cannot retrieve a registry for a null class.");
        }
        return find(clazz).orElseThrow(() ->
                new StructuraException("No polymorphic registry registered for " + clazz.getSimpleName()));
    }

    /**
     * Removes the registry of a polymorphic interface from this set.
     *
     * @param clazz the polymorphic interface
     * @return true if a registry was removed
     */
    public boolean unregister(Class<? extends Loadable> clazz) {
        return clazz != null && registries.remove(clazz) != null;
    }
}
