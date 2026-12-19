package com.codewalnut.searchhub.catalog;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import java.util.List;

import com.codewalnut.searchhub.catalog.ProductDtos.Item;
import org.junit.jupiter.api.Test;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;

class ProductSearchServiceTest {
    private final MongoTemplate mongo = mock(MongoTemplate.class);
    private final ProductSearchService service = new ProductSearchService(mongo);

    @Test
    void normalizesWithRootLocaleAndComputesLiteralPrefixBound() {
        assertEquals("alpha", ProductSearchService.normalizeQuery(" ALPHA "));
        assertEquals("a+b", ProductSearchService.normalizeQuery(" A+B "));
        assertEquals("alphb", ProductSearchService.exclusivePrefixUpperBound("alpha"));
        assertEquals("b", ProductSearchService.exclusivePrefixUpperBound("a"));
        String maxCodePoint = new String(Character.toChars(Character.MAX_CODE_POINT));
        assertNull(ProductSearchService.exclusivePrefixUpperBound(maxCodePoint));
        assertEquals("b", ProductSearchService.exclusivePrefixUpperBound("a" + maxCodePoint));
    }

    @Test
    void combinesMongoCountAndBoundedPageAndReportsExactPages() {
        when(mongo.count(any(Query.class), eq(Product.class))).thenReturn(3L);
        when(mongo.find(any(Query.class), eq(Product.class))).thenReturn(List.of(
                new Product("FIX-001", "Alpha Drill", "alpha drill", Category.TOOLS, 10_000, true),
                new Product("FIX-002", "Alpha Drill", "alpha drill", Category.TOOLS, 12_000, true)));

        var result = service.search(" ALPHA ", "TOOLS", 0, 2);

        assertEquals(List.of("FIX-001", "FIX-002"), result.items().stream().map(Item::id).toList());
        assertEquals(3L, result.total());
        assertEquals(2L, result.totalPages());
        assertEquals(2, result.items().size());
        verify(mongo).find(argThat(query -> query.getSkip() == 0 && query.getLimit() == 2), eq(Product.class));
        verify(mongo).count(any(Query.class), eq(Product.class));
    }

    @Test
    void rejectsUnsupportedCategoriesAndOutOfRangeParametersBeforeDatabaseAccess() {
        assertThrows(InvalidRequestException.class, () -> service.search("x", "TO", 0, 20));
        assertThrows(InvalidRequestException.class, () -> service.search("x".repeat(81), null, 0, 20));
        assertThrows(InvalidRequestException.class, () -> service.search("", null, 1001, 20));
        assertThrows(InvalidRequestException.class, () -> service.search("", null, 0, 0));
        verifyNoInteractions(mongo);
    }
}
