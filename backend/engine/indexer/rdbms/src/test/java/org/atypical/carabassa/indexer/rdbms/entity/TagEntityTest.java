package org.atypical.carabassa.indexer.rdbms.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.IntStream;

import org.atypical.carabassa.core.model.enums.ValueType;
import org.atypical.carabassa.core.model.impl.TagImpl;
import org.junit.jupiter.api.Test;

class TagEntityTest {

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

    @Test
    void textOfDecimal() {
        assertEquals("1,234.57", new TagEntity(new TagImpl("alt", 1234.567d)).getTextValue());
    }

    @Test
    void dateThatIsNotValid() {
        TagEntity tag = new TagEntity();

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> tag.setValue("2024-02-30", ValueType.DATE));

        assertEquals("Invalid date value: 2024-02-30", exception.getMessage());
    }

    private List<String> wrongTexts(LocalDate firstDate, int count) {
        List<String> wrongTexts = new ArrayList<>();
        for (LocalDate date = firstDate; date.isBefore(firstDate.plusDays(count)); date = date.plusDays(1)) {
            String text = new TagEntity(new TagImpl("day", date.atStartOfDay(ZoneOffset.UTC).toInstant())).getTextValue();
            if (!date.toString().equals(text)) {
                wrongTexts.add(text + " instead of " + date);
            }
        }
        return wrongTexts;
    }

}
