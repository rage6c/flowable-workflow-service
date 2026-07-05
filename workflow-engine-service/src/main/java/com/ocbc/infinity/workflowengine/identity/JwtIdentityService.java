package com.ocbc.infinity.workflowengine.identity;

import java.util.List;

import com.ocbc.infinity.workflowengine.config.WorkflowEngineProperties;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Service;

@Service
public class JwtIdentityService {

    private final WorkflowEngineProperties properties;

    public JwtIdentityService(WorkflowEngineProperties properties) {
        this.properties = properties;
    }

    public AuthenticatedUser currentUser() {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication instanceof JwtAuthenticationToken jwtAuthentication) {
            var jwt = jwtAuthentication.getToken();
            return new AuthenticatedUser(
                    jwt.getSubject(),
                    jwtAuthentication.getName(),
                    jwt.getClaimAsString("name"),
                    jwt.getClaimAsString("email"),
                    claimAsStringList(jwt.getClaims().get(properties.getSecurity().getJwt().getGroupsClaim()))
            );
        }
        return new AuthenticatedUser("anonymous", "anonymous", null, null, List.of());
    }

    private static List<String> claimAsStringList(Object claim) {
        if (claim instanceof List<?> values) {
            return values.stream().map(String::valueOf).toList();
        }
        if (claim instanceof String singleValue && !singleValue.isBlank()) {
            return List.of(singleValue.split(","));
        }
        return List.of();
    }
}
