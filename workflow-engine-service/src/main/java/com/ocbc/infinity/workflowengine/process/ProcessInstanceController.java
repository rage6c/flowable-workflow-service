package com.ocbc.infinity.workflowengine.process;

import com.ocbc.infinity.workflowengine.common.ApiResponse;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/workflow-engine/process-instances")
public class ProcessInstanceController {

    private final WorkflowProcessService processService;

    public ProcessInstanceController(WorkflowProcessService processService) {
        this.processService = processService;
    }

    @PostMapping
    public ApiResponse<ProcessInstanceResponse> start(@Valid @RequestBody StartProcessRequest request) {
        return ApiResponse.ok(processService.start(request));
    }

    @PostMapping("/{processInstanceId}/cancel")
    public ApiResponse<Void> cancel(
            @PathVariable String processInstanceId,
            @Valid @RequestBody CancelProcessRequest request
    ) {
        processService.cancel(processInstanceId, request);
        return ApiResponse.ok(null);
    }

    @GetMapping("/{processInstanceId}")
    public ApiResponse<ProcessInstanceResponse> query(@PathVariable String processInstanceId) {
        return ApiResponse.ok(processService.query(processInstanceId));
    }
}
