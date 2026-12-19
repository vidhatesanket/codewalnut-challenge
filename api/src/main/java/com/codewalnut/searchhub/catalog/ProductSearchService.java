package com.codewalnut.searchhub.catalog;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Collation;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Service;

import static com.codewalnut.searchhub.catalog.ProductDtos.*;

@Service
public class ProductSearchService {
    private static final int MAX_PAGE = 1000;
    private static final int MAX_SIZE = 100;
    private final MongoTemplate mongo;

    public ProductSearchService(MongoTemplate mongo) {
        this.mongo = mongo;
    }

    public static String normalizeQuery(String query) {
        return query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
    }

    public static String exclusivePrefixUpperBound(String prefix) {
        if (prefix.isEmpty())
            return "";
        int offset = prefix.length();
        while (offset > 0) {
            int previous = prefix.offsetByCodePoints(offset, -1);
            int codePoint = prefix.codePointAt(previous);
            if (codePoint < Character.MAX_CODE_POINT) {
                int nextCodePoint = codePoint + 1;
                if (nextCodePoint == Character.MIN_SURROGATE)
                    nextCodePoint = Character.MIN_SUPPLEMENTARY_CODE_POINT;
                return prefix.substring(0, previous) + new String(Character.toChars(nextCodePoint));
            }
            offset = previous;
        }
        return null;
    }

    public Page search(String rawQuery, String rawCategory, int page, int size) {
        String trimmedQuery = rawQuery == null ? "" : rawQuery.trim();
        if (trimmedQuery.codePointCount(0, trimmedQuery.length()) > 80)
            throw new InvalidRequestException("q must be at most 80 characters");
        String q = normalizeQuery(trimmedQuery);
        if (page < 0 || page > MAX_PAGE)
            throw new InvalidRequestException("page must be between 0 and 1000");
        if (size < 1 || size > MAX_SIZE)
            throw new InvalidRequestException("size must be between 1 and 100");

        String categoryText = rawCategory == null ? "" : rawCategory.trim();
        Category category = null;
        if (!categoryText.isEmpty()) {
            try {
                category = Category.valueOf(categoryText);
            } catch (IllegalArgumentException ex) {
                throw new InvalidRequestException("category must be TOOLS, OFFICE, or ELECTRONICS");
            }
        }

        List<Criteria> filters = new ArrayList<>();
        filters.add(Criteria.where("active").is(true));
        if (!q.isEmpty()) {
            Criteria prefix = Criteria.where("nameKey").gte(q);
            String upperBound = exclusivePrefixUpperBound(q);
            if (upperBound != null)
                prefix.lt(upperBound);
            filters.add(prefix);
        }
        if (category != null)
            filters.add(Criteria.where("category").is(category));
        Criteria predicate = new Criteria().andOperator(filters.toArray(Criteria[]::new));

        Query query = Query.query(predicate).collation(Collation.simple())
                .with(Sort.by(Sort.Order.asc("nameKey"), Sort.Order.asc("_id")))
                .skip((long) page * size)
                .limit(size);
        // Spring Data materializes the complete record before mapping the public DTO,
        // so retain its non-public constructor fields in the Mongo projection.
        query.fields().include("_id", "name", "nameKey", "category", "priceCents", "active");

        long total = mongo.count(Query.query(predicate).collation(Collation.simple()), Product.class);
        List<Item> items = mongo.find(query, Product.class).stream().map(Item::from).toList();
        long totalPages = total == 0 ? 0 : (total + size - 1) / size;
        return new Page(items, page, size, total, totalPages);
    }
}
