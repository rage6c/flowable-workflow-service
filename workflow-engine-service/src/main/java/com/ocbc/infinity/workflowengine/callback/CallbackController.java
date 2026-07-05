package com.ocbc.infinity.workflowengine.callback;

import com.ocbc.infinity.workflowengine.common.ApiResponse;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/workflow-engine/callbacks")
public class CallbackController {

    private final CallbackService callbackService;

    public CallbackController(CallbackService callbackService) {
        this.callbackService = callbackService;
    }

    @PostMapping
    public ApiResponse<WorkflowCallbackResponse> callback(@Valid @RequestBody WorkflowCallbackRequest request) {
        return ApiResponse.ok(callbackService.handle(request));
    }
}
