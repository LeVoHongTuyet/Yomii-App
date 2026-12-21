package com.yomii_app.backend.repository;

import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Predicate;

import java.util.Locale;

public final class StoryTitleSearch {
    private StoryTitleSearch() {}

    public static Predicate contains(CriteriaBuilder builder, Expression<String> title, String keyword) {
        // Chỉ hai dấu % bọc từ khóa được dùng làm wildcard.
        String literal = keyword.strip().toLowerCase(Locale.ROOT)
                .replace("!", "!!").replace("%", "!%").replace("_", "!_");
        return builder.like(builder.lower(title), "%" + literal + "%", '!');
    }
}
