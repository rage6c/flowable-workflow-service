package com.ocbc.infinity.workflowengine.security;

import java.util.List;

public record JwtPrincipal(
        String userId,
        String username,
        String displayName,
        String email,
        List<String> groups
) {
}
