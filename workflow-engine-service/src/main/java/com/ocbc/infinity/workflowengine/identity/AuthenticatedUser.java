package com.ocbc.infinity.workflowengine.identity;

import java.util.List;

public record AuthenticatedUser(
        String userId,
        String username,
        String displayName,
        String email,
        List<String> groups
) {
}
