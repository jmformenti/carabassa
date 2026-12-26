package org.atypical.carabassa.core.model.enums;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Arrays;
import java.util.Date;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.regex.Pattern;

import org.apache.commons.lang3.BooleanUtils;
import org.apache.commons.lang3.StringUtils;

/** What the value of a tag is, and how it is written. */
public enum ValueType {
    STRING("S"), LONG("L"), DOUBLE("F"), DATE("D"), BOOLEAN("B");

    /** Longest text of a value: the rest is cut. */
    public static final int MAX_TEXT_LENGTH = 255;

    private static final Pattern DATE_PATTERN = Pattern.compile("\\d{4}-\\d{2}-\\d{2}");
    private static final Pattern TIMESTAMP_PATTERN = Pattern.compile("\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}:\\d{2}.*");

    private final String code;

    private static final Map<String, ValueType> codes = new HashMap<>();

    static {
        for (ValueType valueType : values()) {
            codes.put(valueType.getCode(), valueType);
        }
    }

    ValueType(String code) {
        this.code = code;
    }

    public String getCode() {
        return code;
    }

    public static ValueType fromCode(String code) {
        return codes.get(code);
    }

    public static ValueType fromName(String name) {
        try {
            return valueOf(name);
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Invalid tag type: " + name);
        }
    }

    /** The type of a value that comes without one. A text that is a date is a DATE, and what is not known a STRING. */
    public static ValueType of(Object value) {
        if (value instanceof Long || value instanceof Integer) {
            return LONG;
        } else if (value instanceof Double || value instanceof Float) {
            return DOUBLE;
        } else if (value instanceof Boolean) {
            return BOOLEAN;
        }
        return toInstant(value) == null ? STRING : DATE;
    }

    /** The value as an object of this type: String, Long, Double, Boolean or Instant. */
    public Object convert(Object value) {
        String text = value instanceof byte[] bytes ? Arrays.toString(bytes) : String.valueOf(value);
        return switch (this) {
            case STRING -> StringUtils.left(text, MAX_TEXT_LENGTH);
            case LONG -> value instanceof Number number ? number.longValue() : parse(text, Long::valueOf);
            case DOUBLE -> value instanceof Number number ? number.doubleValue() : parse(text, Double::valueOf);
            case BOOLEAN -> value instanceof Boolean ? value : BooleanUtils.toBoolean(text);
            case DATE -> {
                Instant date = toInstant(value);
                if (date == null) {
                    throw new IllegalArgumentException("Invalid date value: " + text);
                }
                yield date;
            }
        };
    }

    /** The text of a value of this type, to show it and to search by it. */
    public String toText(Object value) {
        return switch (this) {
            case DOUBLE -> new DecimalFormat("#,###.##", DecimalFormatSymbols.getInstance(Locale.ENGLISH)).format(value);
            case DATE -> DateTimeFormatter.ISO_LOCAL_DATE.withZone(ZoneOffset.UTC).format((Instant) value);
            default -> String.valueOf(value);
        };
    }

    private static <T> T parse(String text, Function<String, T> parser) {
        try {
            return parser.apply(text);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Invalid number value: " + text);
        }
    }

    private static Instant toInstant(Object value) {
        if (value instanceof Instant instant) {
            return instant;
        } else if (value instanceof ZonedDateTime dateTime) {
            return dateTime.toInstant();
        } else if (value instanceof LocalDate date) {
            return date.atStartOfDay(ZoneOffset.UTC).toInstant();
        } else if (value instanceof Date date) {
            return date.toInstant();
        } else if (value instanceof String text) {
            return parseInstant(text);
        }
        return null;
    }

    private static Instant parseInstant(String text) {
        try {
            if (DATE_PATTERN.matcher(text).matches()) {
                return LocalDate.parse(text).atStartOfDay(ZoneOffset.UTC).toInstant();
            } else if (TIMESTAMP_PATTERN.matcher(text).matches()) {
                return Instant.parse(text);
            }
        } catch (DateTimeParseException e) {
            return null;
        }
        return null;
    }
}
