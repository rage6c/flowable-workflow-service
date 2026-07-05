package com.ocbc.infinity.workflowengine.deployment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;

import com.ocbc.infinity.workflowengine.audit.AuditService;
import com.ocbc.infinity.workflowengine.common.WorkflowVersionStatus;
import com.ocbc.infinity.workflowengine.definition.WorkflowDefinitionEntity;
import com.ocbc.infinity.workflowengine.definition.WorkflowDefinitionRepository;
import com.ocbc.infinity.workflowengine.exception.ApiException;
import com.ocbc.infinity.workflowengine.identity.AuthenticatedUser;
import com.ocbc.infinity.workflowengine.identity.JwtIdentityService;
import com.ocbc.infinity.workflowengine.version.WorkflowDefinitionVersionEntity;
import com.ocbc.infinity.workflowengine.version.WorkflowDefinitionVersionRepository;
import org.flowable.engine.RepositoryService;
import org.flowable.engine.repository.Deployment;
import org.flowable.engine.repository.DeploymentBuilder;
import org.flowable.engine.repository.ProcessDefinition;
import org.flowable.engine.repository.ProcessDefinitionQuery;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.multipart.MultipartFile;

@ExtendWith(MockitoExtension.class)
class WorkflowDeploymentServiceTest {

    private static final Instant NOW = Instant.parse("2026-07-05T00:00:00Z");

    @Mock
    RepositoryService repositoryService;

    @Mock
    WorkflowDefinitionRepository definitionRepository;

    @Mock
    WorkflowDefinitionVersionRepository versionRepository;

    @Mock
    JwtIdentityService identityService;

    @Mock
    AuditService auditService;

    WorkflowDeploymentService service;

    @BeforeEach
    void setUp() {
        service = new WorkflowDeploymentService(
                repositoryService,
                definitionRepository,
                versionRepository,
                identityService,
                auditService,
                Clock.fixed(NOW, ZoneOffset.UTC)
        );
    }

    @Test
    void deployNewWorkflowCreatesDefinitionVersionAndActivatesWhenRequested() {
        var metadata = metadata(true);
        var file = bpmnFile();
        var savedDefinition = definition(10L, "MSMod");
        when(definitionRepository.existsByWorkflowKey("MSMod")).thenReturn(false);
        when(identityService.currentUser()).thenReturn(user("admin"));
        when(definitionRepository.save(any())).thenReturn(savedDefinition);
        when(versionRepository.save(any())).thenAnswer(invocation -> {
            var version = invocation.<WorkflowDefinitionVersionEntity>getArgument(0);
            if (version.getId() == null) {
                ReflectionTestUtils.setField(version, "id", 20L);
            }
            return version;
        });
        flowableDeployment("MSMod-v1", "deployment-1", "process-definition-1", "MSMod");

        var response = service.deployNewWorkflow(file, metadata);

        assertThat(response.workflowKey()).isEqualTo("MSMod");
        assertThat(response.versionNo()).isEqualTo(1);
        assertThat(response.status()).isEqualTo("ACTIVE");
        assertThat(savedDefinition.getActiveVersionId()).isEqualTo(20L);
        var versionCaptor = ArgumentCaptor.forClass(WorkflowDefinitionVersionEntity.class);
        verify(versionRepository, times(2)).save(versionCaptor.capture());
        assertThat(versionCaptor.getAllValues().getFirst().getBpmnSha256()).hasSize(64);
    }

    @Test
    void deployNewWorkflowRejectsDuplicateWorkflowKey() {
        when(definitionRepository.existsByWorkflowKey("MSMod")).thenReturn(true);

        assertThatThrownBy(() -> service.deployNewWorkflow(bpmnFile(), metadata(false)))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("Workflow already exists");
    }

    @Test
    void deployNewVersionIncrementsLatestVersion() {
        var definition = definition(10L, "MSMod");
        var latest = version(1, "old-definition");
        when(definitionRepository.findByWorkflowKey("MSMod")).thenReturn(Optional.of(definition));
        when(versionRepository.findTopByWorkflowDefinitionIdOrderByVersionNoDesc(10L)).thenReturn(Optional.of(latest));
        when(identityService.currentUser()).thenReturn(user("admin"));
        when(versionRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        flowableDeployment("MSMod-v2", "deployment-2", "process-definition-2", "MSMod");

        var response = service.deployNewVersion("MSMod", bpmnFile(), metadata(false));

        assertThat(response.versionNo()).isEqualTo(2);
        assertThat(response.status()).isEqualTo("INACTIVE");
    }

    @Test
    void deploymentRejectsBpmnWithoutExecutableProcess() {
        var definition = definition(10L, "MSMod");
        when(definitionRepository.findByWorkflowKey("MSMod")).thenReturn(Optional.of(definition));
        when(versionRepository.findTopByWorkflowDefinitionIdOrderByVersionNoDesc(10L)).thenReturn(Optional.empty());
        when(identityService.currentUser()).thenReturn(user("admin"));
        flowableDeployment("MSMod-v1", "deployment-1", null, null);

        assertThatThrownBy(() -> service.deployNewVersion("MSMod", bpmnFile(), metadata(false)))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("No executable process found");
    }

    @Test
    void deploymentWrapsUnreadableUpload() throws IOException {
        var definition = definition(10L, "MSMod");
        var file = org.mockito.Mockito.mock(MultipartFile.class);
        when(file.getBytes()).thenThrow(new IOException("broken"));
        when(definitionRepository.findByWorkflowKey("MSMod")).thenReturn(Optional.of(definition));
        when(versionRepository.findTopByWorkflowDefinitionIdOrderByVersionNoDesc(10L)).thenReturn(Optional.empty());
        when(identityService.currentUser()).thenReturn(user("admin"));

        assertThatThrownBy(() -> service.deployNewVersion("MSMod", file, metadata(false)))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("Unable to read BPMN upload");
    }

    private void flowableDeployment(String name, String deploymentId, String processDefinitionId, String processDefinitionKey) {
        var builder = org.mockito.Mockito.mock(DeploymentBuilder.class);
        var deployment = org.mockito.Mockito.mock(Deployment.class);
        var query = org.mockito.Mockito.mock(ProcessDefinitionQuery.class);
        when(repositoryService.createDeployment()).thenReturn(builder);
        when(builder.name(name)).thenReturn(builder);
        when(builder.addBytes(any(), any())).thenReturn(builder);
        when(builder.deploy()).thenReturn(deployment);
        when(deployment.getId()).thenReturn(deploymentId);
        when(repositoryService.createProcessDefinitionQuery()).thenReturn(query);
        when(query.deploymentId(deploymentId)).thenReturn(query);
        if (processDefinitionId == null) {
            when(query.singleResult()).thenReturn(null);
            return;
        }
        var processDefinition = org.mockito.Mockito.mock(ProcessDefinition.class);
        when(query.singleResult()).thenReturn(processDefinition);
        when(processDefinition.getId()).thenReturn(processDefinitionId);
        when(processDefinition.getKey()).thenReturn(processDefinitionKey);
    }

    private static DeploymentMetadataRequest metadata(boolean activate) {
        return new DeploymentMetadataRequest("MSMod", "MSMod", "Microservice modification", "MSM", "SAFE_ONLY", activate);
    }

    private static MockMultipartFile bpmnFile() {
        return new MockMultipartFile("file", "MSMod.example.bpmn", "text/xml", "<definitions />".getBytes());
    }

    private static WorkflowDefinitionEntity definition(Long id, String workflowKey) {
        var definition = new WorkflowDefinitionEntity();
        ReflectionTestUtils.setField(definition, "id", id);
        definition.setWorkflowKey(workflowKey);
        definition.setDisplayName(workflowKey);
        definition.setStatus("ACTIVE");
        return definition;
    }

    private static WorkflowDefinitionVersionEntity version(int versionNo, String processDefinitionId) {
        var version = new WorkflowDefinitionVersionEntity();
        version.setWorkflowDefinitionId(10L);
        version.setVersionNo(versionNo);
        version.setFlowableProcessDefinitionId(processDefinitionId);
        version.setStatus(WorkflowVersionStatus.ACTIVE);
        return version;
    }

    private static AuthenticatedUser user(String userId) {
        return new AuthenticatedUser(userId, userId, userId, userId + "@bank.example", java.util.List.of("System Admin"));
    }
}
