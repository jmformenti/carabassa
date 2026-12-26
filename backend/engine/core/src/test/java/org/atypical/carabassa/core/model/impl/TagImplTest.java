package org.atypical.carabassa.core.model.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigInteger;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.IntStream;

import org.atypical.carabassa.core.model.Tag;
import org.atypical.carabassa.core.model.enums.ValueType;
import org.junit.jupiter.api.Test;

class TagImplTest {

    private static final Instant DAY = Instant.parse("2024-02-29T00:00:00Z");
    private static final Instant NIGHT = Instant.parse("2024-02-29T23:30:15Z");

    @Test
    void valueWithoutType() {
        checkValue("Anna", null, ValueType.STRING, "Anna", "Anna");
        checkValue("a".repeat(300), null, ValueType.STRING, "a".repeat(255), "a".repeat(255));
        checkValue("1234.567", null, ValueType.STRING, "1234.567", "1234.567");
        checkValue(new byte[] { 1, 2 }, null, ValueType.STRING, "[1, 2]", "[1, 2]");
        checkValue(new BigInteger("9223372036854775808"), null, ValueType.STRING, "9223372036854775808",
                "9223372036854775808");
        checkValue(7, null, ValueType.LONG, 7L, "7");
        checkValue(1234567L, null, ValueType.LONG, 1234567L, "1234567");
        checkValue(1234.567d, null, ValueType.DOUBLE, 1234.567d, "1,234.57");
        checkValue(0.5f, null, ValueType.DOUBLE, 0.5d, "0.5");
        checkValue(true, null, ValueType.BOOLEAN, true, "true");
    }

    @Test
    void dateWithoutType() {
        checkValue("2024-02-29", null, ValueType.DATE, DAY, "2024-02-29");
        checkValue("2024-02-29T23:30:15Z", null, ValueType.DATE, NIGHT, "2024-02-29");
        checkValue("2024-03-01T01:30:15+02:00", null, ValueType.DATE, NIGHT, "2024-02-29");
        checkValue(NIGHT, null, ValueType.DATE, NIGHT, "2024-02-29");
        checkValue(NIGHT.atZone(ZoneId.of("Asia/Tokyo")), null, ValueType.DATE, NIGHT, "2024-02-29");
        checkValue(LocalDate.of(2024, 2, 29), null, ValueType.DATE, DAY, "2024-02-29");
        checkValue(Date.from(NIGHT), null, ValueType.DATE, NIGHT, "2024-02-29");
        // they look like a date, but that day or that hour does not exist
        checkValue("2024-02-30", null, ValueType.STRING, "2024-02-30", "2024-02-30");
        checkValue("2024-02-29T25:00:00Z", null, ValueType.STRING, "2024-02-29T25:00:00Z", "2024-02-29T25:00:00Z");
    }

    @Test
    void valueWithType() {
        checkValue("2024-02-29", ValueType.STRING, ValueType.STRING, "2024-02-29", "2024-02-29");
        checkValue(7, ValueType.STRING, ValueType.STRING, "7", "7");
        checkValue("7", ValueType.LONG, ValueType.LONG, 7L, "7");
        checkValue(7.9d, ValueType.LONG, ValueType.LONG, 7L, "7");
        checkValue("1234.567", ValueType.DOUBLE, ValueType.DOUBLE, 1234.567d, "1,234.57");
        checkValue(7, ValueType.DOUBLE, ValueType.DOUBLE, 7d, "7");
        checkValue("yes", ValueType.BOOLEAN, ValueType.BOOLEAN, true, "true");
        checkValue("Anna", ValueType.BOOLEAN, ValueType.BOOLEAN, false, "false");
        checkValue("2024-02-29", ValueType.DATE, ValueType.DATE, DAY, "2024-02-29");
        checkValue(NIGHT, ValueType.DATE, ValueType.DATE, NIGHT, "2024-02-29");
    }

    @Test
    void valueThatIsNotOfItsType() {
        checkInvalid("many", ValueType.LONG, "Invalid number value: many");
        checkInvalid("1,5", ValueType.DOUBLE, "Invalid number value: 1,5");
        checkInvalid("2024-02-30", ValueType.DATE, "Invalid date value: 2024-02-30");
        checkInvalid(7, ValueType.DATE, "Invalid date value: 7");
    }

    @Test
    void withoutValue() {
        Tag tag = new TagImpl("person", null, ValueType.STRING, null);

        assertNull(tag.getValue());
        assertNull(tag.getTextValue());
    }

    @Test
    void sameTag() {
        Tag tag = new TagImpl("rating", "5", ValueType.LONG, new BoundingBoxImpl(1, 2, 30, 40));

        assertEquals(tag, new TagImpl("rating", 5, null, new BoundingBoxImpl(1, 2, 30, 40)));
        assertEquals(tag.hashCode(), new TagImpl("rating", 5, null, new BoundingBoxImpl(1, 2, 30, 40)).hashCode());
        assertNotEquals(tag, new TagImpl("score", 5, null, new BoundingBoxImpl(1, 2, 30, 40)));
        assertNotEquals(tag, new TagImpl("rating", "5", null, new BoundingBoxImpl(1, 2, 30, 40)));
        assertNotEquals(tag, new TagImpl("rating", 6, null, new BoundingBoxImpl(1, 2, 30, 40)));
        assertNotEquals(tag, new TagImpl("rating", 5));
    }

    @Test
    void copy() {
        TagImpl tag = new TagImpl("rating", "5", ValueType.STRING, new BoundingBoxImpl(1, 2, 30, 40));
        tag.setId(3L);
        tag.setCreation(NIGHT);

        Tag copy = new TagImpl(tag);

        assertEquals(tag, copy);
        assertEquals(3L, copy.getId());
        assertEquals(NIGHT, copy.getCreation());
    }

    @Test
    void textOfDatesWrittenBySeveralThreads() throws Exception {
        final int THREADS = 8;
        final int DATES = 1_000;

        // GIVEN
        List<Callable<List<String>>> tasks = IntStream.range(0, THREADS)
                .<Callable<List<String>>>mapToObj(thread -> () -> wrongTexts(LocalDate.of(2000 + thread, 1, 1), DATES))
                .toList();

        // WHEN
        List<String> wrongTexts = new ArrayList<>();
        try (ExecutorService executor = Executors.newFixedThreadPool(THREADS)) {
            for (Future<List<String>> result : executor.invokeAll(tasks)) {
                wrongTexts.addAll(result.get());
            }
        }

        // THEN
        assertEquals(0, wrongTexts.size(), () -> wrongTexts.size() + " wrong texts, such as " + wrongTexts.get(0));
    }

    private void checkValue(Object value, ValueType type, ValueType expectedType, Object expectedValue,
            String expectedText) {
        Tag tag = new TagImpl("name", value, type, null);

        assertEquals(expectedType, tag.getValueType(), () -> "Type of " + value);
        assertEquals(expectedValue, tag.getValue());
        assertEquals(expectedText, tag.getTextValue());
    }

    private void checkInvalid(Object value, ValueType type, String message) {
        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> new TagImpl("name", value, type, null));

        assertEquals(message, exception.getMessage());
    }

    private List<String> wrongTexts(LocalDate firstDate, int count) {
        List<String> wrongTexts = new ArrayList<>();
        for (LocalDate date = firstDate; date.isBefore(firstDate.plusDays(count)); date = date.plusDays(1)) {
            String text = new TagImpl("day", date.atStartOfDay(ZoneOffset.UTC).toInstant()).getTextValue();
            if (!date.toString().equals(text)) {
                wrongTexts.add(text + " instead of " + date);
            }
        }
        return wrongTexts;
    }

}
