package com.example.logistics.common.ui;

import org.springframework.data.domain.Page;
import org.springframework.web.util.UriComponentsBuilder;

import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.TreeSet;

/** Shared pagination metadata and links for server-rendered lists. */
public record PaginationView(int number, int size, long total, long first, long last, String noun,
                             List<Integer> numbers, String path, Map<String, Object> filters) {
    /** Builds a compact page range and preserves the supplied filters in every link. */
    public static PaginationView of(Page<?> page, String noun, String path, Map<String, Object> filters) {
        var numbers = new TreeSet<Integer>();
        int current = page.getNumber();
        int end = page.getTotalPages() - 1;
        if (end >= 0) {
            numbers.add(0);
            numbers.add(end);
            for (int i = Math.max(0, current - 2); i <= Math.min(end, current + 2); i++) {
                numbers.add(i);
            }
        }
        long offset = page.getPageable().getOffset();
        return new PaginationView(current, page.getSize(), page.getTotalElements(),
                page.isEmpty() ? 0 : offset + 1, offset + page.getNumberOfElements(),
                noun, List.copyOf(numbers), path, Map.copyOf(filters));
    }

    /** Collects non-null filter values for pagination links. */
    public static Map<String, Object> filters(Object... pairs) {
        Map<String, Object> filters = new LinkedHashMap<>();
        for (int i = 0; i < pairs.length; i += 2) {
            if (pairs[i + 1] != null) {
                filters.put((String) pairs[i], pairs[i + 1]);
            }
        }
        return filters;
    }

    /** Builds a link to a page while retaining the current filters. */
    public String url(int page, int pageSize) {
        var builder = UriComponentsBuilder.fromPath(path);
        filters.forEach(builder::queryParam);
        return builder.queryParam("page", page).queryParam("size", pageSize).build().encode().toUriString();
    }
}
