package com.ocbc.infinity.workflowengine.task;

import java.util.List;

import com.ocbc.infinity.workflowengine.common.ApiResponse;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/workflow-engine/tasks")
public class TaskController {

    private final WorkflowTaskService taskService;

    public TaskController(WorkflowTaskService taskService) {
        this.taskService = taskService;
    }

    @GetMapping("/my")
    public ApiResponse<List<TaskSummaryResponse>> myTasks(@RequestParam(required = false) String workflowKey) {
        return ApiResponse.ok(taskService.myTasks(workflowKey));
    }

    @PostMapping("/{taskId}/claim")
    public ApiResponse<TaskSummaryResponse> claim(@PathVariable String taskId) {
        return ApiResponse.ok(taskService.claim(taskId));
    }

    @PostMapping("/{taskId}/unclaim")
    public ApiResponse<TaskSummaryResponse> unclaim(@PathVariable String taskId) {
        return ApiResponse.ok(taskService.unclaim(taskId));
    }

    @PostMapping("/{taskId}/complete")
    public ApiResponse<CompleteTaskResponse> complete(
            @PathVariable String taskId,
            @Valid @RequestBody CompleteTaskRequest request
    ) {
        return ApiResponse.ok(taskService.complete(taskId, request));
    }
}
