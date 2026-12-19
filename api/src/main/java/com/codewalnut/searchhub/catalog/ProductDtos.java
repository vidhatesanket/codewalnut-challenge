package com.codewalnut.searchhub.catalog;

import java.util.List;

public final class ProductDtos {
    private ProductDtos() {
    }

    public record Item(String id, String name, Category category, int priceCents) {
        static Item from(Product product) {
            return new Item(product.id(), product.name(), product.category(), product.priceCents());
        }
    }

    public record Page(List<Item> items, int page, int size, long total, long totalPages) {
    }
}
