package com.ocbc.infinity.workflowengine.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;

import com.ocbc.infinity.workflowengine.common.WorkflowConstants;
import com.ocbc.infinity.workflowengine.config.WorkflowEngineProperties;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

class AuthorizationServiceTest {

    @Test
    void isWorkflowAdminReturnsTrueWhenJwtGroupMatchesConfiguredAdminGroup() {
        var properties = new WorkflowEngineProperties();
        properties.getSecurity().setAdminGroups(List.of("WORKFLOW_ENGINE_ADMIN"));
        var service = new AuthorizationService(properties);
        var authentication = new TestingAuthenticationToken(
                "user",
                null,
                List.of(new SimpleGrantedAuthority(WorkflowConstants.GROUP_AUTHORITY_PREFIX + "WORKFLOW_ENGINE_ADMIN"))
        );

        assertThat(service.isWorkflowAdmin(authentication)).isTrue();
    }

    @Test
    void isWorkflowAdminRejectsUnauthenticatedOrNonAdminUsers() {
        var properties = new WorkflowEngineProperties();
        properties.getSecurity().setAdminGroups(List.of("WORKFLOW_ENGINE_ADMIN"));
        var service = new AuthorizationService(properties);
        var authentication = mock(TestingAuthenticationToken.class);
        when(authentication.isAuthenticated()).thenReturn(false);

        assertThat(service.isWorkflowAdmin(null)).isFalse();
        assertThat(service.isWorkflowAdmin(authentication)).isFalse();
    }
}
