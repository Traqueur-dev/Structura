package fr.traqueur.structura.conversion;

import java.time.Duration;
import java.time.format.DateTimeParseException;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The two forms of a {@link Duration} in a document: the short form a person writes ({@code 30s},
 * {@code 5m}, {@code 1h30m}, {@code 2d}, {@code 250ms}) and ISO-8601 ({@code PT30S}).
 *
 * <p>The short form is a sequence of whole numbers each followed by a unit, {@code d}, {@code h},
 * {@code m}, {@code s} or {@code ms}, each unit at most once and from the largest to the smallest; spaces
 * between the parts are allowed ({@code 1h 30m}). The writer uses the short form.</p>
 */
public final class DurationFormat {

    private static final Pattern PART = Pattern.compile("(\\d+)(ms|d|h|m|s)");
    private static final String[] ORDER = {"d", "h", "m", "s", "ms"};

    private DurationFormat() {}

    /**
     * Reads a duration written in the short form or in ISO-8601.
     *
     * @param text the text of the value
     * @return the duration
     * @throws IllegalArgumentException if the text is neither form
     */
    public static Duration parse(String text) {
        String trimmed = text.trim();
        if (trimmed.isEmpty()) {
            throw new IllegalArgumentException("empty duration");
        }
        char first = Character.toUpperCase(trimmed.charAt(0));
        if (first == 'P' || ((first == '-' || first == '+') && trimmed.length() > 1
                && Character.toUpperCase(trimmed.charAt(1)) == 'P')) {
            try {
                return Duration.parse(trimmed);
            } catch (DateTimeParseException e) {
                throw new IllegalArgumentException("invalid ISO-8601 duration", e);
            }
        }

        String compact = trimmed.replace(" ", "");
        Matcher matcher = PART.matcher(compact);
        Duration total = Duration.ZERO;
        int position = 0;
        int lastUnit = -1;
        while (matcher.find()) {
            if (matcher.start() != position) {
                throw new IllegalArgumentException("invalid duration");
            }
            int unit = indexOf(matcher.group(2));
            if (unit <= lastUnit) {
                throw new IllegalArgumentException("units must go from the largest to the smallest, each once");
            }
            lastUnit = unit;
            long amount = Long.parseLong(matcher.group(1));
            total = total.plus(switch (matcher.group(2)) {
                case "d" -> Duration.ofDays(amount);
                case "h" -> Duration.ofHours(amount);
                case "m" -> Duration.ofMinutes(amount);
                case "s" -> Duration.ofSeconds(amount);
                default -> Duration.ofMillis(amount);
            });
            position = matcher.end();
        }
        if (position == 0 || position != compact.length()) {
            throw new IllegalArgumentException("invalid duration");
        }
        return total;
    }

    /**
     * Writes a duration in the short form: {@code 1h30m}, {@code 45s}, {@code 0s}. A negative duration, or
     * one with a fraction of a millisecond, has no short form and is written in ISO-8601.
     *
     * @param duration the duration
     * @return its text
     */
    public static String format(Duration duration) {
        if (duration.isNegative() || duration.getNano() % 1_000_000 != 0) {
            return duration.toString();
        }
        if (duration.isZero()) {
            return "0s";
        }
        StringBuilder text = new StringBuilder();
        append(text, duration.toDaysPart(), "d");
        append(text, duration.toHoursPart(), "h");
        append(text, duration.toMinutesPart(), "m");
        append(text, duration.toSecondsPart(), "s");
        append(text, duration.toMillisPart(), "ms");
        return text.toString();
    }

    private static void append(StringBuilder text, long amount, String unit) {
        if (amount != 0) {
            text.append(amount).append(unit);
        }
    }

    private static int indexOf(String unit) {
        for (int i = 0; i < ORDER.length; i++) {
            if (ORDER[i].equals(unit)) {
                return i;
            }
        }
        return -1;
    }
}
