package com.ocbc.infinity.workflowengine.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class WorkflowBusinessClientTest {

    @Test
    void startSendsWorkflowMetadataHeaders() {
        var builder = RestClient.builder().baseUrl("http://business-service");
        var server = MockRestServiceServer.bindTo(builder).build();
        var client = new WorkflowBusinessClient(builder.build());
        server.expect(requestTo("http://business-service/api/workflow-orchestration/start"))
                .andExpect(header("X-Workflow-Key", "MSMod"))
                .andExpect(header("X-Workflow-Version", "3"))
                .andExpect(header("X-Business-Key", "REQ-1"))
                .andRespond(withSuccess("""
                        {
                          "accepted": true,
                          "requestId": "RID-1",
                          "requestNumber": "REQ-1",
                          "businessStatus": "Pending",
                          "variables": {},
                          "candidateUsers": [],
                          "candidateGroups": []
                        }
                        """, MediaType.APPLICATION_JSON));

        var response = client.start(new BusinessStartRequest(
                "MSMod",
                3,
                "REQ-1",
                new BusinessStartRequest.Actor("U1", "User One", List.of("TA Admin")),
                Map.of()
        ));

        assertThat(response.accepted()).isTrue();
        server.verify();
    }

    @Test
    void evaluateActionSendsProcessMetadataHeaders() {
        var builder = RestClient.builder().baseUrl("http://business-service");
        var server = MockRestServiceServer.bindTo(builder).build();
        var client = new WorkflowBusinessClient(builder.build());
        server.expect(requestTo("http://business-service/api/workflow-orchestration/actions/evaluate"))
                .andExpect(header("X-Workflow-Key", "MSMod"))
                .andExpect(header("X-Workflow-Version", "4"))
                .andExpect(header("X-Process-Instance-Id", "proc-1"))
                .andRespond(withSuccess("""
                        {
                          "decision": "SUCCESS",
                          "businessStatus": "Approved",
                          "variables": {},
                          "candidateUsers": [],
                          "candidateGroups": []
                        }
                        """, MediaType.APPLICATION_JSON));

        var response = client.evaluateAction(new ActionEvaluationRequest(
                "MSMod",
                4,
                "proc-1",
                "task-1",
                "TAApproval",
                "Approve",
                "ok",
                new ActionEvaluationRequest.Actor("U1", List.of("TA Admin")),
                Map.of(),
                Map.of()
        ));

        assertThat(response.success()).isTrue();
        server.verify();
    }

    @Test
    void executeServiceTaskSendsWorkflowAndBusinessHeaders() {
        var builder = RestClient.builder().baseUrl("http://business-service");
        var server = MockRestServiceServer.bindTo(builder).build();
        var client = new WorkflowBusinessClient(builder.build());
        server.expect(requestTo("http://business-service/api/workflow-orchestration/service-tasks/execute"))
                .andExpect(header("X-Workflow-Key", "MSMod"))
                .andExpect(header("X-Workflow-Version", "5"))
                .andExpect(header("X-Process-Instance-Id", "proc-2"))
                .andExpect(header("X-Business-Key", "REQ-2"))
                .andRespond(withSuccess("""
                        {
                          "mode": "SYNC",
                          "status": "SUCCESS",
                          "businessStatus": "Done",
                          "variables": {}
                        }
                        """, MediaType.APPLICATION_JSON));

        var response = client.executeServiceTask(new ServiceTaskRequest(
                "MSMod",
                5,
                "proc-2",
                "REQ-2",
                "Finalize",
                "finalize",
                Map.of()
        ));

        assertThat(response.status()).isEqualTo("SUCCESS");
        server.verify();
    }
}
