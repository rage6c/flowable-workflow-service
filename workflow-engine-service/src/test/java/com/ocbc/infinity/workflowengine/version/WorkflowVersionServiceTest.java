package com.ocbc.infinity.workflowengine.version;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import com.ocbc.infinity.workflowengine.audit.AuditService;
import com.ocbc.infinity.workflowengine.common.WorkflowVersionStatus;
import com.ocbc.infinity.workflowengine.definition.WorkflowDefinitionEntity;
import com.ocbc.infinity.workflowengine.definition.WorkflowDefinitionRepository;
import com.ocbc.infinity.workflowengine.exception.ApiException;
import com.ocbc.infinity.workflowengine.identity.AuthenticatedUser;
import com.ocbc.infinity.workflowengine.identity.JwtIdentityService;
import org.flowable.engine.RepositoryService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class WorkflowVersionServiceTest {

    private static final Instant NOW = Instant.parse("2026-07-05T00:00:00Z");

    @Mock
    WorkflowDefinitionRepository definitionRepository;

    @Mock
    WorkflowDefinitionVersionRepository versionRepository;

    @Mock
    RepositoryService repositoryService;

    @Mock
    JwtIdentityService identityService;

    @Mock
    AuditService auditService;

    WorkflowVersionService service;

    @BeforeEach
    void setUp() {
        service = new WorkflowVersionService(
                definitionRepository,
                versionRepository,
                repositoryService,
                identityService,
                auditService,
                Clock.fixed(NOW, ZoneOffset.UTC)
        );
    }

    @Test
    void activeVersionReturnsActiveDefinitionVersion() {
        var definition = definition(10L, 20L);
        var active = version(20L, 2, WorkflowVersionStatus.ACTIVE);
        when(definitionRepository.findByWorkflowKey("MSMod")).thenReturn(Optional.of(definition));
        when(versionRepository.findById(20L)).thenReturn(Optional.of(active));

        assertThat(service.activeVersion("MSMod")).isSameAs(active);
    }

    @Test
    void activeVersionRejectsWhenNoActiveVersionExists() {
        when(definitionRepository.findByWorkflowKey("MSMod")).thenReturn(Optional.of(definition(10L, null)));

        assertThatThrownBy(() -> service.activeVersion("MSMod"))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("No active workflow version");
    }

    @Test
    void versionsReturnsNewestFirstResponses() {
        var definition = definition(10L, 20L);
        when(definitionRepository.findByWorkflowKey("MSMod")).thenReturn(Optional.of(definition));
        when(versionRepository.findByWorkflowDefinitionIdOrderByVersionNoDesc(10L))
                .thenReturn(List.of(version(22L, 2, WorkflowVersionStatus.ACTIVE), version(21L, 1, WorkflowVersionStatus.INACTIVE)));

        var versions = service.versions("MSMod");

        assertThat(versions).extracting(WorkflowVersionResponse::versionNo).containsExactly(2, 1);
    }

    @Test
    void activateMakesTargetActiveAndPreviousInactive() {
        var definition = definition(10L, 21L);
        var previous = version(21L, 1, WorkflowVersionStatus.ACTIVE);
        var target = version(22L, 2, WorkflowVersionStatus.INACTIVE);
        when(definitionRepository.findByWorkflowKey("MSMod")).thenReturn(Optional.of(definition));
        when(versionRepository.findByWorkflowDefinitionIdAndVersionNo(10L, 2)).thenReturn(Optional.of(target));
        when(versionRepository.findByWorkflowDefinitionIdAndStatus(10L, WorkflowVersionStatus.ACTIVE)).thenReturn(Optional.of(previous));
        when(identityService.currentUser()).thenReturn(user("admin"));

        var response = service.activate("MSMod", 2);

        assertThat(response.status()).isEqualTo("ACTIVE");
        assertThat(previous.getStatus()).isEqualTo(WorkflowVersionStatus.INACTIVE);
        assertThat(target.getActivatedBy()).isEqualTo("admin");
        assertThat(definition.getActiveVersionId()).isEqualTo(22L);
        verify(repositoryService).activateProcessDefinitionById("proc-def-2");
    }

    @Test
    void suspendClearsActiveVersionAndSuspendsFlowableDefinition() {
        var definition = definition(10L, 22L);
        var target = version(22L, 2, WorkflowVersionStatus.ACTIVE);
        when(definitionRepository.findByWorkflowKey("MSMod")).thenReturn(Optional.of(definition));
        when(versionRepository.findByWorkflowDefinitionIdAndVersionNo(10L, 2)).thenReturn(Optional.of(target));

        var response = service.suspend("MSMod", 2);

        assertThat(response.status()).isEqualTo("SUSPENDED");
        assertThat(definition.getActiveVersionId()).isNull();
        verify(repositoryService).suspendProcessDefinitionById("proc-def-2");
    }

    @Test
    void activateRejectsSuspendedVersion() {
        var definition = definition(10L, 21L);
        when(definitionRepository.findByWorkflowKey("MSMod")).thenReturn(Optional.of(definition));
        when(versionRepository.findByWorkflowDefinitionIdAndVersionNo(10L, 2))
                .thenReturn(Optional.of(version(22L, 2, WorkflowVersionStatus.SUSPENDED)));

        assertThatThrownBy(() -> service.activate("MSMod", 2))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("Suspended version cannot be activated");
    }

    @Test
    void rollbackDelegatesToActivate() {
        var definition = definition(10L, 21L);
        var target = version(22L, 2, WorkflowVersionStatus.INACTIVE);
        when(definitionRepository.findByWorkflowKey("MSMod")).thenReturn(Optional.of(definition));
        when(versionRepository.findByWorkflowDefinitionIdAndVersionNo(10L, 2)).thenReturn(Optional.of(target));
        when(versionRepository.findByWorkflowDefinitionIdAndStatus(10L, WorkflowVersionStatus.ACTIVE)).thenReturn(Optional.empty());
        when(identityService.currentUser()).thenReturn(user("admin"));

        assertThat(service.rollback("MSMod", 2).versionNo()).isEqualTo(2);
    }

    private static WorkflowDefinitionEntity definition(Long id, Long activeVersionId) {
        var definition = new WorkflowDefinitionEntity();
        ReflectionTestUtils.setField(definition, "id", id);
        definition.setWorkflowKey("MSMod");
        definition.setActiveVersionId(activeVersionId);
        definition.setStatus("ACTIVE");
        return definition;
    }

    private static WorkflowDefinitionVersionEntity version(Long id, int versionNo, WorkflowVersionStatus status) {
        var version = new WorkflowDefinitionVersionEntity();
        ReflectionTestUtils.setField(version, "id", id);
        version.setWorkflowDefinitionId(10L);
        version.setVersionNo(versionNo);
        version.setStatus(status);
        version.setFlowableProcessDefinitionId("proc-def-" + versionNo);
        return version;
    }

    private static AuthenticatedUser user(String userId) {
        return new AuthenticatedUser(userId, userId, userId, userId + "@bank.example", List.of("System Admin"));
    }
}
