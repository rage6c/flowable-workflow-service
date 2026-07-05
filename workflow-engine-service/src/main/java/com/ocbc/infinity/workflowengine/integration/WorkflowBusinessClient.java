package com.ocbc.infinity.workflowengine.integration;

import com.ocbc.infinity.workflowengine.exception.ApiException;
import com.ocbc.infinity.workflowengine.exception.ErrorCode;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

@Component
public class WorkflowBusinessClient {

    private final RestClient businessRestClient;

    public WorkflowBusinessClient(RestClient businessRestClient) {
        this.businessRestClient = businessRestClient;
    }

    public BusinessStartResponse start(BusinessStartRequest request) {
        var response = businessRestClient.post()
                .uri("/api/workflow-orchestration/start")
                .body(request)
                .retrieve()
                .body(BusinessStartResponse.class);
        if (response == null || !response.accepted()) {
            throw new ApiException(ErrorCode.BUSINESS_VALIDATION_FAILED, HttpStatus.UNPROCESSABLE_ENTITY, "Business service rejected start request");
        }
        return response;
    }

    public ActionEvaluationResponse evaluateAction(ActionEvaluationRequest request) {
        var response = businessRestClient.post()
                .uri("/api/workflow-orchestration/actions/evaluate")
                .body(request)
                .retrieve()
                .body(ActionEvaluationResponse.class);
        if (response == null) {
            throw new ApiException(ErrorCode.INTERNAL_ERROR, HttpStatus.BAD_GATEWAY, "Business action response was empty");
        }
        return response;
    }

    public ServiceTaskResponse executeServiceTask(ServiceTaskRequest request) {
        var response = businessRestClient.post()
                .uri("/api/workflow-orchestration/service-tasks/execute")
                .body(request)
                .retrieve()
                .body(ServiceTaskResponse.class);
        if (response == null) {
            throw new ApiException(ErrorCode.INTERNAL_ERROR, HttpStatus.BAD_GATEWAY, "Business service-task response was empty");
        }
        return response;
    }
}
