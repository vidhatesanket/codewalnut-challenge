package com.codewalnut.searchhub.catalog;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import org.springframework.validation.annotation.Validated;

@RestController
@RequestMapping("/api/products")
@Validated
public class ProductController {
    private final ProductSearchService searchService;
    private final ProductVisibilityService visibilityService;

    public ProductController(ProductSearchService searchService, ProductVisibilityService visibilityService) {
        this.searchService = searchService;
        this.visibilityService = visibilityService;
    }

    @GetMapping("/search")
    public ProductDtos.Page search(
            @RequestParam(defaultValue = "") String q,
            @RequestParam(required = false) String category,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return searchService.search(q, category, page, size);
    }

    public record VisibilityRequest(@NotNull @JsonDeserialize(using = StrictBooleanDeserializer.class) Boolean active) {
    }

    @PatchMapping("/{id}/visibility")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void setVisibility(@PathVariable String id, @Valid @RequestBody VisibilityRequest request) {
        visibilityService.setActive(id, request.active());
    }
}
