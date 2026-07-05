package com.ocbc.infinity.workflowengine.definition;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.List;
import java.util.Optional;

import com.ocbc.infinity.workflowengine.common.WorkflowVersionStatus;
import com.ocbc.infinity.workflowengine.exception.ApiException;
import com.ocbc.infinity.workflowengine.version.WorkflowDefinitionVersionEntity;
import com.ocbc.infinity.workflowengine.version.WorkflowDefinitionVersionRepository;
import org.flowable.engine.RepositoryService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class WorkflowDefinitionServiceTest {

    @Mock
    WorkflowDefinitionRepository definitionRepository;

    @Mock
    WorkflowDefinitionVersionRepository versionRepository;

    @Mock
    RepositoryService repositoryService;

    @Test
    void definitionsMapsCatalogRows() {
        var definition = definition(10L, "MSMod");
        when(definitionRepository.findAll()).thenReturn(List.of(definition));
        var service = new WorkflowDefinitionService(definitionRepository, versionRepository, repositoryService);

        var definitions = service.definitions();

        assertThat(definitions).hasSize(1);
        assertThat(definitions.getFirst().workflowKey()).isEqualTo("MSMod");
        assertThat(definitions.getFirst().activeVersionId()).isEqualTo(20L);
    }

    @Test
    void bpmnXmlReturnsRepositoryModel() {
        var definition = definition(10L, "MSMod");
        var version = version(1, "proc-def-1");
        when(definitionRepository.findByWorkflowKey("MSMod")).thenReturn(Optional.of(definition));
        when(versionRepository.findByWorkflowDefinitionIdAndVersionNo(10L, 1)).thenReturn(Optional.of(version));
        when(repositoryService.getProcessModel("proc-def-1"))
                .thenReturn(new ByteArrayInputStream("<definitions />".getBytes()));
        var service = new WorkflowDefinitionService(definitionRepository, versionRepository, repositoryService);

        assertThat(service.bpmnXml("MSMod", 1)).isEqualTo("<definitions />");
    }

    @Test
    void bpmnXmlWrapsReadFailure() throws IOException {
        var definition = definition(10L, "MSMod");
        var version = version(1, "proc-def-1");
        var brokenStream = org.mockito.Mockito.mock(ByteArrayInputStream.class);
        when(brokenStream.readAllBytes()).thenThrow(new IOException("broken"));
        when(definitionRepository.findByWorkflowKey("MSMod")).thenReturn(Optional.of(definition));
        when(versionRepository.findByWorkflowDefinitionIdAndVersionNo(10L, 1)).thenReturn(Optional.of(version));
        when(repositoryService.getProcessModel("proc-def-1")).thenReturn(brokenStream);
        var service = new WorkflowDefinitionService(definitionRepository, versionRepository, repositoryService);

        assertThatThrownBy(() -> service.bpmnXml("MSMod", 1))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("Unable to read BPMN XML");
    }

    private static WorkflowDefinitionEntity definition(Long id, String workflowKey) {
        var definition = new WorkflowDefinitionEntity();
        ReflectionTestUtils.setField(definition, "id", id);
        definition.setWorkflowKey(workflowKey);
        definition.setDisplayName("MSMod");
        definition.setDescription("Microservice modification");
        definition.setPrefix("MSM");
        definition.setActiveVersionId(20L);
        definition.setStatus("ACTIVE");
        return definition;
    }

    private static WorkflowDefinitionVersionEntity version(int versionNo, String processDefinitionId) {
        var version = new WorkflowDefinitionVersionEntity();
        version.setVersionNo(versionNo);
        version.setFlowableProcessDefinitionId(processDefinitionId);
        version.setStatus(WorkflowVersionStatus.ACTIVE);
        return version;
    }
}
