package org.atypical.carabassa.indexer.rdbms.entity.specification;

import org.apache.commons.lang3.time.DateUtils;
import org.atypical.carabassa.core.model.Dataset;
import org.atypical.carabassa.core.model.SearchCondition;
import org.atypical.carabassa.core.model.SearchCriteria;
import org.atypical.carabassa.core.model.enums.ItemType;
import org.atypical.carabassa.core.model.enums.PeriodType;
import org.atypical.carabassa.core.model.enums.SearchOperator;
import org.atypical.carabassa.indexer.rdbms.entity.IndexedItemEntity;
import org.atypical.carabassa.indexer.rdbms.entity.DatasetEntity_;
import org.atypical.carabassa.indexer.rdbms.entity.IndexedItemEntity_;
import org.atypical.carabassa.indexer.rdbms.entity.TagEntity;
import org.atypical.carabassa.indexer.rdbms.entity.TagEntity_;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.util.Pair;

import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Order;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;

import java.math.BigDecimal;
import java.text.ParseException;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.GregorianCalendar;
import java.util.List;

public class ItemSpecification implements Specification<IndexedItemEntity> {

    private static final long serialVersionUID = -8307610449472579379L;

    private static final String ATTR_ID = "id";
    private static final String ATTR_TYPE = "type";
    private static final String ATTR_ON = "on";
    private static final String ATTR_FROM = "from";
    private static final String ATTR_TO = "to";
    private static final String ATTR_MISSING_TAG = "missing_tag";

    private static final String FULL_DATE = "yyyy-MM-dd";
    private static final String MONTH_DATE = "yyyy-MM";
    private static final String YEAR_DATE = "yyyy";

    private final Dataset dataset;
    private final SearchCriteria searchCriteria;
    private final Sort sort;

    public ItemSpecification(Dataset dataset, SearchCriteria searchCriteria, Sort sort) {
        this.dataset = dataset;
        this.searchCriteria = searchCriteria;
        this.sort = sort;
    }

    @Override
    public Predicate toPredicate(Root<IndexedItemEntity> root, CriteriaQuery<?> query, CriteriaBuilder builder) {

        final List<Predicate> predicates = new ArrayList<>();

        if (this.dataset != null) {
            predicates.add(builder.equal(root.get(IndexedItemEntity_.DATASET).get(DatasetEntity_.ID), this.dataset.getId()));
        }

        for (SearchCondition condition : searchCriteria.getConditions()) {
            predicates.add(toPredicateFromCondition(condition, root, query, builder));
        }

        if (sort != null && sort.isSorted() && query.getResultType() != Long.class
                && query.getResultType() != long.class) {
            List<Order> orders = new ArrayList<>();
            sort.forEach(order -> {
                List<String> entityProperties = java.util.Arrays.asList(
                        "id", "type", "filename", "format", "hash", "size", "creation", "modification", "archiveTime", "dataset");
                if (entityProperties.contains(order.getProperty())) {
                    if (order.isAscending()) {
                        orders.add(builder.asc(root.get(order.getProperty())));
                    } else {
                        orders.add(builder.desc(root.get(order.getProperty())));
                    }
                } else {
                    // Assume it's a tag name, like "duplicated.group": the numbers are sorted as numbers
                    for (Expression<?> value : List.of(tagNumber(order, query, builder, root),
                            tagText(order, query, builder, root))) {
                        orders.add(order.isAscending() ? builder.asc(value) : builder.desc(value));
                    }
                }
            });
            orders.add(builder.asc(root.get(IndexedItemEntity_.ID)));
            query.orderBy(orders);
        } else {
            query.orderBy(builder.asc(root.get(IndexedItemEntity_.ARCHIVE_TIME)),
                    builder.asc(root.get(IndexedItemEntity_.ID)));
        }

        return builder.and(predicates.toArray(new Predicate[0]));
    }

    // An item can have several values of the tag: the lowest one counts in ascending order, and the greatest in descending
    private Subquery<Double> tagNumber(Sort.Order order, CriteriaQuery<?> query, CriteriaBuilder builder,
            Root<IndexedItemEntity> root) {
        Subquery<Double> subquery = query.subquery(Double.class);
        Root<TagEntity> tag = subquery.from(TagEntity.class);
        Expression<Double> number = numberOf(builder, tag);
        return subquery.select(order.isAscending() ? builder.min(number) : builder.max(number))
                .where(hasName(order, builder, root, tag));
    }

    private Subquery<String> tagText(Sort.Order order, CriteriaQuery<?> query, CriteriaBuilder builder,
            Root<IndexedItemEntity> root) {
        Subquery<String> subquery = query.subquery(String.class);
        Root<TagEntity> tag = subquery.from(TagEntity.class);
        Expression<String> text = tag.get(TagEntity_.TEXT_VALUE);
        // only of the values that are not numbers, or it would break the ties before the next field to sort by
        return subquery.select(order.isAscending() ? builder.least(text) : builder.greatest(text))
                .where(hasName(order, builder, root, tag), builder.isNull(numberOf(builder, tag)));
    }

    private Predicate hasName(Sort.Order order, CriteriaBuilder builder, Root<IndexedItemEntity> root, Root<TagEntity> tag) {
        return builder.and(builder.equal(tag.get(TagEntity_.ITEM_ID), root.get(IndexedItemEntity_.ID)),
                builder.equal(tag.get(TagEntity_.NAME), order.getProperty()));
    }

    private Predicate toPredicateFromCondition(SearchCondition condition, Root<IndexedItemEntity> root,
                                               CriteriaQuery<?> query, CriteriaBuilder builder) {

        if (condition.getOperation() == null) {
            return existsTagCondition(query, null, condition.getValue().toString(), builder, root);
        } else if (condition.getOperation() == SearchOperator.EQUAL) {
            Pair<Instant, Instant> periodDates;
            switch (condition.getKey()) {
                case ATTR_ID:
                    return builder.equal(root.get(IndexedItemEntity_.ID), parseId(condition.getValue().toString()));
                case ATTR_TYPE:
                    return builder.equal(root.get(IndexedItemEntity_.TYPE),
                            ItemType.fromCode(condition.getValue().toString()));
                case ATTR_ON:
                    periodDates = getPeriodDates(condition.getValue().toString());
                    return builder.between(root.get(IndexedItemEntity_.ARCHIVE_TIME), periodDates.getFirst(),
                            periodDates.getSecond());
                case ATTR_FROM:
                    periodDates = getPeriodDates(condition.getValue().toString());
                    return builder.greaterThanOrEqualTo(root.get(IndexedItemEntity_.ARCHIVE_TIME),
                            periodDates.getFirst());
                case ATTR_TO:
                    periodDates = getPeriodDates(condition.getValue().toString());
                    return builder.lessThanOrEqualTo(root.get(IndexedItemEntity_.ARCHIVE_TIME),
                            periodDates.getSecond());
                case ATTR_MISSING_TAG:
                    return builder.not(existsTagCondition(query, condition.getValue().toString(), null, builder, root));
                default:
                    return existsTagCondition(query, condition.getKey(), condition.getValue().toString(), builder, root);
            }
        } else if (condition.getOperation() == SearchOperator.LESS_THAN ||
                   condition.getOperation() == SearchOperator.GREATER_THAN ||
                   condition.getOperation() == SearchOperator.LESS_THAN_EQUAL ||
                   condition.getOperation() == SearchOperator.GREATER_THAN_EQUAL) {
            if (ATTR_ID.equals(condition.getKey())) {
                return compare(builder, root.<Long>get(IndexedItemEntity_.ID), condition.getOperation(),
                        parseId(condition.getValue().toString()));
            } else {
                return existsNumericTagCondition(query, condition.getKey(), condition.getValue().toString(), condition.getOperation(), builder, root);
            }
        }
        throw new IllegalArgumentException(String.format("Operation %s not implemented yet", condition.getOperation()));
    }

    private Predicate existsTagCondition(CriteriaQuery<?> query, String tagName, String tagValue,
                                         CriteriaBuilder builder, Root<IndexedItemEntity> root) {
        return buildTagConditionSubquery(query, tagName, tagValue, null, builder, root);
    }

    private Predicate existsNumericTagCondition(CriteriaQuery<?> query, String tagName, String tagValue, SearchOperator op,
                                                CriteriaBuilder builder, Root<IndexedItemEntity> root) {
        return buildTagConditionSubquery(query, tagName, tagValue, op, builder, root);
    }

    private Predicate buildTagConditionSubquery(CriteriaQuery<?> query, String tagName, String tagValue, SearchOperator op,
                                                CriteriaBuilder builder, Root<IndexedItemEntity> root) {
        Subquery<Long> subquery = query.subquery(Long.class);
        Root<TagEntity> subRoot = subquery.from(TagEntity.class);
        subquery.select(subRoot.get(TagEntity_.ITEM_ID));

        List<Predicate> subPredicates = new ArrayList<>();
        subPredicates.add(builder.equal(subRoot.get(TagEntity_.ITEM_ID), root.get(IndexedItemEntity_.ID)));

        if (tagName != null) {
            subPredicates.add(resolveTagNamePredicate(builder, subRoot, tagName));
        }

        if (tagValue != null) {
            if (op == null || op == SearchOperator.EQUAL) {
                Predicate textPredicate = builder.equal(builder.lower(subRoot.get(TagEntity_.TEXT_VALUE)),
                        builder.lower(builder.literal(tagValue)));
                BigDecimal number = parseNumber(tagValue);
                if (number == null) {
                    subPredicates.add(textPredicate);
                } else {
                    // the text of a decimal is rounded, so compare the number too
                    subPredicates.add(builder.or(textPredicate,
                            builder.equal(subRoot.get(TagEntity_.DOUBLE_VALUE), number.doubleValue()),
                            isLong(number) ? builder.equal(subRoot.get(TagEntity_.LONG_VALUE), number.longValueExact())
                                    : builder.disjunction()));
                }
            } else {
                BigDecimal number = parseNumber(tagValue);
                if (number == null) {
                    throw new IllegalArgumentException("Invalid numeric value for operator " + op + ": " + tagValue);
                }
                Expression<Long> longValue = subRoot.get(TagEntity_.LONG_VALUE);
                // compared as a whole number if possible: as decimals, the biggest ones lose their last digits
                subPredicates.add(builder.or(
                        compare(builder, subRoot.<Double>get(TagEntity_.DOUBLE_VALUE), op, number.doubleValue()),
                        isLong(number) ? compare(builder, longValue, op, number.longValueExact())
                                : compare(builder, builder.toDouble(longValue), op, number.doubleValue())));
            }
        }

        subquery.where(subPredicates.toArray(new Predicate[0]));
        return builder.exists(subquery);
    }

    private <T extends Comparable<T>> Predicate compare(CriteriaBuilder builder, Expression<T> number, SearchOperator op,
            T value) {
        return switch (op) {
            case GREATER_THAN -> builder.greaterThan(number, value);
            case LESS_THAN -> builder.lessThan(number, value);
            case GREATER_THAN_EQUAL -> builder.greaterThanOrEqualTo(number, value);
            case LESS_THAN_EQUAL -> builder.lessThanOrEqualTo(number, value);
            default -> throw new IllegalArgumentException("Unsupported operation for a number: " + op);
        };
    }

    private Expression<Double> numberOf(CriteriaBuilder builder, Root<TagEntity> tag) {
        return builder.coalesce(tag.<Double>get(TagEntity_.DOUBLE_VALUE), builder.toDouble(tag.<Long>get(TagEntity_.LONG_VALUE)));
    }

    private Long parseId(String value) {
        try {
            return Long.valueOf(value);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Invalid id: " + value);
        }
    }

    private BigDecimal parseNumber(String value) {
        try {
            // BigDecimal, unlike Double.parseDouble, rejects texts such as "10.5d" or "NaN"
            return new BigDecimal(value);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private boolean isLong(BigDecimal number) {
        return number.stripTrailingZeros().scale() <= 0 && number.compareTo(BigDecimal.valueOf(Long.MIN_VALUE)) >= 0
                && number.compareTo(BigDecimal.valueOf(Long.MAX_VALUE)) <= 0;
    }

    private Predicate resolveTagNamePredicate(CriteriaBuilder builder, Root<TagEntity> subRoot, String tagName) {
        return builder.equal(builder.lower(subRoot.get(TagEntity_.NAME)),
                builder.lower(builder.literal(tagName)));
    }

    private Pair<Instant, Instant> getPeriodDates(String value) {
        Instant startDate;
        try {
            startDate = dateIgnoringTimeZoneToInstant(DateUtils.parseDateStrictly(value, FULL_DATE));
            return PeriodType.DAY.getPeriodDates(startDate);
        } catch (ParseException e) {
            try {
                startDate = dateIgnoringTimeZoneToInstant(DateUtils.parseDateStrictly(value, MONTH_DATE));
                return PeriodType.MONTH.getPeriodDates(startDate);
            } catch (ParseException e1) {
                try {
                    startDate = dateIgnoringTimeZoneToInstant(DateUtils.parseDateStrictly(value, YEAR_DATE));
                    return PeriodType.YEAR.getPeriodDates(startDate);
                } catch (ParseException e2) {
                    throw new IllegalArgumentException(String.format("Error parsing date value %s", value));
                }
            }
        }
    }

    private Instant dateIgnoringTimeZoneToInstant(Date date) {
        Calendar calendar = new GregorianCalendar();
        calendar.setTime(date);
        return LocalDateTime.of(calendar.get(Calendar.YEAR), calendar.get(Calendar.MONTH) + 1,
                calendar.get(Calendar.DAY_OF_MONTH), 0, 0).toInstant(ZoneOffset.UTC);
    }
}
