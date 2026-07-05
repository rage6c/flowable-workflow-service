package com.ocbc.infinity.workflowengine.security;

import com.ocbc.infinity.workflowengine.common.WorkflowConstants;
import com.ocbc.infinity.workflowengine.config.WorkflowEngineProperties;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;

@Service("authorizationService")
public class AuthorizationService {

    private final WorkflowEngineProperties properties;

    public AuthorizationService(WorkflowEngineProperties properties) {
        this.properties = properties;
    }

    public boolean isWorkflowAdmin(Authentication authentication) {
        if (authentication == null || !authentication.isAuthenticated()) {
            return false;
        }
        var authorities = authentication.getAuthorities().stream()
                .map(authority -> authority.getAuthority())
                .toList();
        return properties.getSecurity().getAdminGroups().stream()
                .map(group -> WorkflowConstants.GROUP_AUTHORITY_PREFIX + group)
                .anyMatch(authorities::contains);
    }
}
