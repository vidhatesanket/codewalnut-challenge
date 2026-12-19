package com.codewalnut.searchhub.catalog;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

@Document("products")
public record Product(@Id String id, String name, String nameKey, Category category, int priceCents, boolean active) {
}
