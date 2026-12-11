package fr.traqueur.structura.writers.serializer;

import fr.traqueur.structura.schema.Schema;
import fr.traqueur.structura.schema.Schema.Discriminator;
import fr.traqueur.structura.schema.Schema.Shape;
import org.yaml.snakeyaml.comments.CommentLine;
import org.yaml.snakeyaml.comments.CommentType;
import org.yaml.snakeyaml.nodes.MappingNode;
import org.yaml.snakeyaml.nodes.Node;
import org.yaml.snakeyaml.nodes.NodeTuple;
import org.yaml.snakeyaml.nodes.ScalarNode;
import org.yaml.snakeyaml.nodes.SequenceNode;

import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;

/**
 * Writes the description of each key ({@code @Description} or {@code @Options(description)}) as a comment
 * above it, and the description of the record at the top of the document.
 *
 * <p>The node tree is walked along the {@link Schema} of the record, which knows every key as it is
 * written: inline components, polymorphic sub-types, elements of a list and values of a map. A key the
 * schema does not know, such as one written by a custom writer, gets no comment.</p>
 */
final class DescriptionComments {

    /** The sections already described, for a recursive record whose schema does not repeat its keys. */
    private final Map<Type, Schema> sections = new HashMap<>();
    /** Whether a key node may receive a comment: a key a person wrote keeps the comments they wrote. */
    private final Predicate<Node> commentable;

    /** The top-level section, whose described keys stand apart with a blank line. */
    private final Node root;

    private DescriptionComments(Node root, Predicate<Node> commentable) {
        this.root = root;
        this.commentable = commentable;
    }

    /**
     * Adds the descriptions of {@code schema} to a node tree.
     *
     * @param root        the represented document
     * @param schema      the schema of the record it holds
     * @param commentable whether a key node may receive a comment
     */
    static void annotate(Node root, Schema schema, Predicate<Node> commentable) {
        new DescriptionComments(root, commentable).walk(root, schema, null);
        if (root instanceof MappingNode mapping && !mapping.getValue().isEmpty()) {
            Node first = mapping.getValue().getFirst().getKeyNode();
            schema.description().filter(text -> commentable.test(first)).ifPresent(text -> {
                List<CommentLine> lines = new ArrayList<>(lines(text));
                lines.add(blankLine());
                List<CommentLine> own = first.getBlockComments();
                if (own != null) {
                    lines.addAll(own.stream().filter(line -> line.getCommentType() != CommentType.BLANK_LINE).toList());
                }
                first.setBlockComments(lines);
            });
        }
    }

    private void walk(Node node, Schema schema, MappingNode parent) {
        schema = resolve(schema);
        switch (schema.shape()) {
            case SECTION -> {
                if (node instanceof MappingNode mapping) section(mapping, schema);
            }
            case LIST -> {
                if (node instanceof SequenceNode sequence && schema.items().isPresent()) {
                    for (Node item : sequence.getValue()) walk(item, schema.items().get(), null);
                }
            }
            case MAP -> {
                if (node instanceof MappingNode mapping && schema.values().isPresent()) {
                    for (NodeTuple tuple : mapping.getValue()) walk(tuple.getValueNode(), schema.values().get(), mapping);
                }
            }
            case POLYMORPHIC -> {
                if (node instanceof MappingNode mapping) {
                    MappingNode holder = schema.discriminatorPlacement().orElse(null) == Discriminator.PARENT
                            ? parent : mapping;
                    subtype(schema, holder).ifPresent(subtype -> section(mapping, subtype));
                }
            }
            default -> { }
        }
    }

    private Schema resolve(Schema schema) {
        if (schema.shape() != Shape.SECTION) {
            return schema;
        }
        if (schema.recursive()) {
            return sections.getOrDefault(schema.type(), schema);
        }
        sections.putIfAbsent(schema.type(), schema);
        return schema;
    }

    private void section(MappingNode mapping, Schema section) {
        Map<String, Schema> properties = new LinkedHashMap<>();
        Set<String> generated = new HashSet<>();
        for (Schema property : section.properties()) {
            if (property.key() != null) properties.put(property.key(), property);
            if (property.shape() == Shape.POLYMORPHIC
                    && property.discriminatorPlacement().orElse(null) == Discriminator.PARENT) {
                // Its discriminator, next to it, is described by Structura, not by the record
                property.discriminator().ifPresent(generated::add);
            }
        }
        section.inlinePolymorphic().ifPresent(inline -> inlineSubtype(inline, mapping, properties));

        if (section.keyProperty().isPresent()) {
            // {keyValue: {other keys}}: the key names the entry, the other keys sit under it
            Schema key = section.keyProperty().get();
            for (NodeTuple tuple : mapping.getValue()) {
                comment(tuple.getKeyNode(), key.description(), mapping, tuple);
                if (tuple.getValueNode() instanceof MappingNode entry) keys(entry, properties, generated, section);
            }
            return;
        }
        keys(mapping, properties, generated, section);
    }

    private void keys(MappingNode mapping, Map<String, Schema> properties, Set<String> generated, Schema section) {
        for (NodeTuple tuple : mapping.getValue()) {
            if (!(tuple.getKeyNode() instanceof ScalarNode key)) continue;
            Schema property = properties.get(key.getValue());
            if (property != null) {
                if (!generated.contains(key.getValue())) comment(key, property.description(), mapping, tuple);
                walk(tuple.getValueNode(), property, mapping);
                continue;
            }
            Optional<Schema> keyed = keySelected(properties, key.getValue());
            if (keyed.isPresent()) {
                walk(tuple.getValueNode(), keyed.get(), mapping);
            } else if (section.remaining().isPresent()) {
                walk(tuple.getValueNode(), section.remaining().get(), mapping);
            }
        }
    }

    /**
     * {@return the sub-type named by a key, for a polymorphic component written under the name of its sub-type}
     */
    private static Optional<Schema> keySelected(Map<String, Schema> properties, String key) {
        return properties.values().stream()
                .filter(property -> property.shape() == Shape.POLYMORPHIC
                        && property.discriminatorPlacement().orElse(null) == Discriminator.KEY)
                .map(property -> property.subtypes().get(key))
                .filter(Objects::nonNull)
                .findFirst();
    }

    private void inlineSubtype(Schema inline, MappingNode mapping, Map<String, Schema> properties) {
        if (inline.discriminatorPlacement().orElse(null) == Discriminator.PRESENT_KEY) {
            for (NodeTuple tuple : mapping.getValue()) {
                if (!(tuple.getKeyNode() instanceof ScalarNode key)) continue;
                Schema subtype = inline.subtypes().get(key.getValue());
                if (subtype == null) continue;
                Schema resolved = resolve(subtype);
                boolean ownSection = resolved.properties().stream()
                        .anyMatch(property -> key.getValue().equals(property.key()));
                if (ownSection) {
                    addAll(properties, resolved);
                } else {
                    walk(tuple.getValueNode(), resolved, mapping);
                }
                return;
            }
            return;
        }
        subtype(inline, mapping).map(this::resolve).ifPresent(subtype -> addAll(properties, subtype));
    }

    private static void addAll(Map<String, Schema> properties, Schema section) {
        for (Schema property : section.properties()) {
            if (property.key() != null) properties.putIfAbsent(property.key(), property);
        }
    }

    /**
     * {@return the sub-type named by the discriminator found in {@code holder}}
     */
    private static Optional<Schema> subtype(Schema polymorphic, MappingNode holder) {
        if (holder == null || polymorphic.discriminator().isEmpty()) {
            return Optional.empty();
        }
        String discriminator = polymorphic.discriminator().get();
        for (NodeTuple tuple : holder.getValue()) {
            if (tuple.getKeyNode() instanceof ScalarNode key && key.getValue().equals(discriminator)
                    && tuple.getValueNode() instanceof ScalarNode name) {
                return Optional.ofNullable(polymorphic.subtypes().get(name.getValue()));
            }
        }
        return Optional.empty();
    }

    private void comment(Node key, Optional<String> description, MappingNode mapping, NodeTuple tuple) {
        if (description.isEmpty() || !commentable.test(key)) {
            return;
        }
        List<CommentLine> lines = new ArrayList<>();
        if (mapping == root && mapping.getValue().getFirst() != tuple) {
            // At the top level, a described key stands apart from the one above it. Not deeper: SnakeYAML
            // indents a blank line, which would leave trailing spaces
            lines.add(blankLine());
        }
        lines.addAll(lines(description.get()));
        key.setBlockComments(lines);
    }

    private static List<CommentLine> lines(String text) {
        return text.lines()
                .map(line -> new CommentLine(null, null, line.isBlank() ? "" : " " + line.strip(), CommentType.BLOCK))
                .toList();
    }

    private static CommentLine blankLine() {
        return new CommentLine(null, null, "", CommentType.BLANK_LINE);
    }
}
