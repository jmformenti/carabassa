package org.atypical.carabassa.core.search;

import org.apache.commons.lang3.time.DateUtils;
import org.atypical.carabassa.core.model.SearchCriteria;
import org.atypical.carabassa.core.model.enums.PeriodType;
import org.atypical.carabassa.core.model.enums.SearchOperator;
import org.junit.jupiter.api.Test;
import org.springframework.data.util.Pair;

import java.text.DateFormat;
import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class SearchCriteriaParserTest {

    @Test
    void testCriteriaParser() {
        SearchCriteria searchCriteria = SearchCriteriaParser.parse("att:test test2 att2: 123");

        assertFalse(searchCriteria.isEmpty());
        assertEquals(3, searchCriteria.getConditions().size());
        assertEquals("att", searchCriteria.getConditions().get(0).getKey());
        assertEquals(SearchOperator.EQUAL, searchCriteria.getConditions().get(0).getOperation());
        assertEquals("test", searchCriteria.getConditions().get(0).getValue());
        assertEquals("test2", searchCriteria.getConditions().get(1).getValue());
        assertEquals("att2", searchCriteria.getConditions().get(2).getKey());
        assertEquals(SearchOperator.EQUAL, searchCriteria.getConditions().get(2).getOperation());
        assertEquals("123", searchCriteria.getConditions().get(2).getValue());

        SearchCriteria searchCriteriaNumeric = SearchCriteriaParser.parse("score>=5 price<=10 weight>2 height<1");
        assertEquals(4, searchCriteriaNumeric.getConditions().size());
        assertEquals(SearchOperator.GREATER_THAN_EQUAL, searchCriteriaNumeric.getConditions().get(0).getOperation());
        assertEquals("5", searchCriteriaNumeric.getConditions().get(0).getValue());
        assertEquals(SearchOperator.LESS_THAN_EQUAL, searchCriteriaNumeric.getConditions().get(1).getOperation());
        assertEquals("10", searchCriteriaNumeric.getConditions().get(1).getValue());
        assertEquals(SearchOperator.GREATER_THAN, searchCriteriaNumeric.getConditions().get(2).getOperation());
        assertEquals("2", searchCriteriaNumeric.getConditions().get(2).getValue());
        assertEquals(SearchOperator.LESS_THAN, searchCriteriaNumeric.getConditions().get(3).getOperation());
        assertEquals("1", searchCriteriaNumeric.getConditions().get(3).getValue());
    }

    @Test
    void testQuotesAndBackslashes() {
        // search -> expected text
        Map<String, String> texts = Map.of(
                "\"the \\\"old\\\" town\"", "the \"old\" town",
                "\"it\\\"s\"", "it\"s",
                "\"a\\\\b\"", "a\\b",
                "\"ends with \\\\\"", "ends with \\",
                "\"C:\\photos\"", "C:\\photos",
                "\"a\\\nb\"", "a\\\nb");

        texts.forEach((quoted, expected) -> {
            SearchCriteria searchCriteria = SearchCriteriaParser.parse("place:" + quoted + " " + quoted + ":2 " + quoted);

            assertEquals(3, searchCriteria.getConditions().size());
            assertEquals("place", searchCriteria.getConditions().get(0).getKey());
            assertEquals(expected, searchCriteria.getConditions().get(0).getValue());
            assertEquals(expected.toLowerCase(Locale.ROOT), searchCriteria.getConditions().get(1).getKey());
            assertEquals("2", searchCriteria.getConditions().get(1).getValue());
            assertEquals(expected, searchCriteria.getConditions().get(2).getValue());
        });
    }

    @Test
    void testLongQuotedText() {
        String text = "word ".repeat(10_000);

        assertEquals(text, SearchCriteriaParser.parse("place:\"" + text + "\"").getConditions().get(0).getValue());
    }

    @Test
    void testDatesCompletion() throws ParseException {
        DateFormat formatter = new SimpleDateFormat("yyyy-MM-dd");
        assertEquals("2005-01-01",
                formatter.format(DateUtils.parseDateStrictly("2005", "yyyy", "yyyy-MM", "yyyy-MM-dd")));
        assertEquals("2005-08-01",
                formatter.format(DateUtils.parseDateStrictly("2005-08", "yyyy", "yyyy-MM", "yyyy-MM-dd")));
        assertEquals("2005-08-05",
                formatter.format(DateUtils.parseDateStrictly("2005-08-05", "yyyy", "yyyy-MM", "yyyy-MM-dd")));
    }

    @Test
    void testPeriodTypes() {
        DateTimeFormatter formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss").withZone(ZoneOffset.UTC);

        LocalDate date = LocalDate.of(2005, 1, 1);

        Pair<Instant, Instant> period = PeriodType.DAY.getPeriodDates(date, ZoneOffset.UTC);
        assertEquals("2005-01-01 00:00:00", formatter.format(period.getFirst()));
        assertEquals("2005-01-01 23:59:59", formatter.format(period.getSecond()));

        period = PeriodType.MONTH.getPeriodDates(date, ZoneOffset.UTC);
        assertEquals("2005-01-01 00:00:00", formatter.format(period.getFirst()));
        assertEquals("2005-01-31 23:59:59", formatter.format(period.getSecond()));

        period = PeriodType.YEAR.getPeriodDates(date, ZoneOffset.UTC);
        assertEquals("2005-01-01 00:00:00", formatter.format(period.getFirst()));
        assertEquals("2005-12-31 23:59:59", formatter.format(period.getSecond()));
    }

    @Test
    void testPeriodTypesInAnotherTimeZone() {
        // the clocks go forward that day, so it only has 23 hours
        Pair<Instant, Instant> period = PeriodType.DAY.getPeriodDates(LocalDate.of(2005, 3, 27),
                ZoneId.of("Europe/Andorra"));

        assertEquals(Instant.parse("2005-03-26T23:00:00Z"), period.getFirst());
        assertEquals(Instant.parse("2005-03-27T21:59:59Z"), period.getSecond());
    }

}
