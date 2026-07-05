package com.ocbc.infinity.workflowengine.definition;

import java.util.List;

import com.ocbc.infinity.workflowengine.common.ApiResponse;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/workflow-engine/workflows")
public class WorkflowDefinitionController {

    private final WorkflowDefinitionService definitionService;

    public WorkflowDefinitionController(WorkflowDefinitionService definitionService) {
        this.definitionService = definitionService;
    }

    @GetMapping
    public ApiResponse<List<WorkflowDefinitionResponse>> definitions() {
        return ApiResponse.ok(definitionService.definitions());
    }

    @GetMapping(value = "/{workflowKey}/versions/{versionNo}/bpmn", produces = MediaType.APPLICATION_XML_VALUE)
    public String bpmnXml(@PathVariable String workflowKey, @PathVariable int versionNo) {
        return definitionService.bpmnXml(workflowKey, versionNo);
    }
}
