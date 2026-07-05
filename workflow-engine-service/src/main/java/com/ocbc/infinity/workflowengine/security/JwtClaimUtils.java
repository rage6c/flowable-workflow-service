package com.ocbc.infinity.workflowengine.security;

import java.util.List;

public final class JwtClaimUtils {

    private JwtClaimUtils() {
    }

    public static List<String> stringList(Object claim) {
        if (claim instanceof List<?> values) {
            return values.stream().map(String::valueOf).toList();
        }
        if (claim instanceof String singleValue && !singleValue.isBlank()) {
            return List.of(singleValue.split(","));
        }
        return List.of();
    }
}
