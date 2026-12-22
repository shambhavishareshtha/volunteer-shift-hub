package edu.sst.volunteershifthub.service;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;

import edu.sst.volunteershifthub.error.ApiException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

final class Input {
    private static final Pattern TAG = Pattern.compile("[a-z0-9][a-z0-9 _-]{0,39}");
    private static final Instant FIRST_DATE = Instant.parse("0000-01-01T00:00:00Z");
    private static final Instant AFTER_LAST_DATE = Instant.parse("+10001-01-01T00:00:00Z");

    private Input() {}

    static String text(String value, String field) {
        if (value.isBlank() || value.indexOf(0) >= 0) {
            throw ApiException.badInput(field + " must contain text without NUL characters.");
        }
        return value.strip();
    }

    static String email(String value) {
        String normalized = text(value, "email").toLowerCase(Locale.ROOT);
        if (normalized.length() > 254) {
            throw ApiException.badInput("The normalized email exceeds 254 characters.");
        }
        return normalized;
    }

    static String tag(String value) {
        String normalized = value.strip().toLowerCase(Locale.ROOT);
        if (!TAG.matcher(normalized).matches()) {
            throw ApiException.badInput("Tags must have 1–40 characters: letters, digits, spaces, '_' or '-'.");
        }
        return normalized;
    }

    static Set<String> tags(Collection<String> values) {
        Set<String> normalized = new TreeSet<>();
        for (String value : values) {
            normalized.add(tag(value));
        }
        return normalized;
    }

    static PageRequest page(int page, int size, Sort sort) {
        if (page < 0 || page > 10000 || size < 1 || size > 100) {
            throw ApiException.badInput("page must be 0–10000 and size must be 1–100.");
        }
        return PageRequest.of(page, size, sort);
    }

    record DiscoveryFilter(String tag, boolean hasDates, Instant from, Instant to) {
        static DiscoveryFilter of(String tag, OffsetDateTime from, OffsetDateTime to) {
            Instant start = boundary(from, FIRST_DATE);
            Instant end = boundary(to, AFTER_LAST_DATE);
            if (!start.isBefore(end)) {
                throw ApiException.badInput("from must be before to.");
            }
            return new DiscoveryFilter(tag == null ? "" : Input.tag(tag), from != null || to != null, start, end);
        }

        private static Instant boundary(OffsetDateTime date, Instant fallback) {
            if (date == null) {
                return fallback;
            }
            if (date.getYear() < 1 || date.getYear() > 9999) {
                throw ApiException.badInput("Filter dates must have a year from 1 through 9999.");
            }
            return date.toInstant();
        }
    }
}
