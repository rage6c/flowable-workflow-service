package com.ocbc.infinity.workflowengine.integration;

import com.ocbc.infinity.workflowengine.exception.ApiException;
import com.ocbc.infinity.workflowengine.exception.ErrorCode;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

@Component
public class WorkflowBusinessClient {

    static final String WORKFLOW_KEY_HEADER = "X-Workflow-Key";
    static final String WORKFLOW_VERSION_HEADER = "X-Workflow-Version";
    static final String PROCESS_INSTANCE_ID_HEADER = "X-Process-Instance-Id";
    static final String BUSINESS_KEY_HEADER = "X-Business-Key";

    private final RestClient businessRestClient;

    public WorkflowBusinessClient(RestClient businessRestClient) {
        this.businessRestClient = businessRestClient;
    }

    public BusinessStartResponse start(BusinessStartRequest request) {
        var response = businessRestClient.post()
                .uri("/api/workflow-orchestration/start")
                .headers(headers -> workflowHeaders(
                        headers,
                        request.workflowKey(),
                        request.workflowVersion(),
                        null,
                        request.businessKey()
                ))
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
                .headers(headers -> workflowHeaders(
                        headers,
                        request.workflowKey(),
                        request.workflowVersion(),
                        request.processInstanceId(),
                        null
                ))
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
                .headers(headers -> workflowHeaders(
                        headers,
                        request.workflowKey(),
                        request.workflowVersion(),
                        request.processInstanceId(),
                        request.businessKey()
                ))
                .body(request)
                .retrieve()
                .body(ServiceTaskResponse.class);
        if (response == null) {
            throw new ApiException(ErrorCode.INTERNAL_ERROR, HttpStatus.BAD_GATEWAY, "Business service-task response was empty");
        }
        return response;
    }

    private static void workflowHeaders(
            HttpHeaders headers,
            String workflowKey,
            Integer workflowVersion,
            String processInstanceId,
            String businessKey
    ) {
        setIfPresent(headers, WORKFLOW_KEY_HEADER, workflowKey);
        if (workflowVersion != null) {
            headers.set(WORKFLOW_VERSION_HEADER, String.valueOf(workflowVersion));
        }
        setIfPresent(headers, PROCESS_INSTANCE_ID_HEADER, processInstanceId);
        setIfPresent(headers, BUSINESS_KEY_HEADER, businessKey);
    }

    private static void setIfPresent(HttpHeaders headers, String name, String value) {
        if (value != null && !value.isBlank()) {
            headers.set(name, value);
        }
    }
}
