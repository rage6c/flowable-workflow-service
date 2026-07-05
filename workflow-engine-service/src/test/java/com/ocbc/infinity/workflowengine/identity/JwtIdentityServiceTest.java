package com.ocbc.infinity.workflowengine.identity;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import com.ocbc.infinity.workflowengine.config.WorkflowEngineProperties;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

class JwtIdentityServiceTest {

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void currentUserReadsJwtClaimsAndConfiguredGroupsClaim() {
        var properties = new WorkflowEngineProperties();
        properties.getSecurity().getJwt().setGroupsClaim("roles");
        var jwt = new Jwt(
                "token",
                Instant.parse("2026-07-05T00:00:00Z"),
                Instant.parse("2026-07-05T01:00:00Z"),
                Map.of("alg", "HS256"),
                Map.of("sub", "U1", "name", "User One", "email", "u1@bank.example", "roles", List.of("TA Admin"))
        );
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt, List.of(), "preferred-name"));

        var user = new JwtIdentityService(properties).currentUser();

        assertThat(user.userId()).isEqualTo("U1");
        assertThat(user.username()).isEqualTo("preferred-name");
        assertThat(user.displayName()).isEqualTo("User One");
        assertThat(user.email()).isEqualTo("u1@bank.example");
        assertThat(user.groups()).containsExactly("TA Admin");
    }

    @Test
    void currentUserFallsBackToAnonymousWithoutJwt() {
        var user = new JwtIdentityService(new WorkflowEngineProperties()).currentUser();

        assertThat(user.userId()).isEqualTo("anonymous");
        assertThat(user.groups()).isEmpty();
    }
}
