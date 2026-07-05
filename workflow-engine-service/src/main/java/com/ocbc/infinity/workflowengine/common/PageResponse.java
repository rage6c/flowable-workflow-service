package com.ocbc.infinity.workflowengine.common;

import java.util.List;

public record PageResponse<T>(
        List<T> items,
        int page,
        int size,
        long totalElements
) {
}
