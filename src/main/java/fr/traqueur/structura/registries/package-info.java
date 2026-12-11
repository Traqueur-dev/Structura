/**
 * The registries Structura consults while reading: {@link fr.traqueur.structura.registries.CustomReaderRegistry
 * custom readers}, {@link fr.traqueur.structura.registries.PolymorphicRegistry sub-types of polymorphic interfaces}
 * and {@link fr.traqueur.structura.registries.DefaultValueRegistry default value annotations}. Each has a global
 * instance; readers and polymorphic sub-types can also be given to one processor only.
 */
package fr.traqueur.structura.registries;
