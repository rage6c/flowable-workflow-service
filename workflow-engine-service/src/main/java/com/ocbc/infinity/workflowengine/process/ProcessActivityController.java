package com.ocbc.infinity.workflowengine.process;

import com.ocbc.infinity.workflowengine.common.ApiResponse;
import org.flowable.engine.RuntimeService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/workflow-engine/process-instances")
public class ProcessActivityController {

    private final RuntimeService runtimeService;

    public ProcessActivityController(RuntimeService runtimeService) {
        this.runtimeService = runtimeService;
    }

    @GetMapping("/{processInstanceId}/activities/current")
    public ApiResponse<CurrentActivitiesResponse> currentActivities(@PathVariable String processInstanceId) {
        return ApiResponse.ok(new CurrentActivitiesResponse(
                processInstanceId,
                runtimeService.getActiveActivityIds(processInstanceId)
        ));
    }
}
