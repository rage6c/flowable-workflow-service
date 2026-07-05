package com.ocbc.infinity.workflowengine.audit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import com.ocbc.infinity.workflowengine.common.AuditEventType;
import com.ocbc.infinity.workflowengine.common.AuditResult;
import com.ocbc.infinity.workflowengine.config.RestClientConfig;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.MDC;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

@ExtendWith(MockitoExtension.class)
class AuditServiceTest {

    private static final Instant NOW = Instant.parse("2026-07-05T00:00:00Z");

    @Mock
    AuditEventRepository repository;

    @AfterEach
    void clearThreadContext() {
        SecurityContextHolder.clearContext();
        MDC.clear();
    }

    @Test
    void recordPersistsBasicAuditEvent() {
        var service = new AuditService(repository, Clock.fixed(NOW, ZoneOffset.UTC));
        var captor = ArgumentCaptor.forClass(AuditEventEntity.class);

        service.record(AuditEventType.PROCESS, AuditResult.SUCCESS, "started");

        verify(repository).save(captor.capture());
        assertThat(captor.getValue().getEventType()).isEqualTo(AuditEventType.PROCESS);
        assertThat(captor.getValue().getResult()).isEqualTo(AuditResult.SUCCESS);
        assertThat(captor.getValue().getMessage()).isEqualTo("started");
        assertThat(captor.getValue().getCreatedOn()).isEqualTo(NOW);
    }

    @Test
    void recordTaskEventPersistsWorkflowContext() {
        var service = new AuditService(repository, Clock.fixed(NOW, ZoneOffset.UTC));
        var captor = ArgumentCaptor.forClass(AuditEventEntity.class);

        service.recordTaskEvent("MSMod", "proc-1", "task-1", "approved");

        verify(repository).save(captor.capture());
        assertThat(captor.getValue().getEventType()).isEqualTo(AuditEventType.TASK);
        assertThat(captor.getValue().getWorkflowKey()).isEqualTo("MSMod");
        assertThat(captor.getValue().getProcessInstanceId()).isEqualTo("proc-1");
        assertThat(captor.getValue().getTaskId()).isEqualTo("task-1");
    }

    @Test
    void recordPersistsExplicitContextActorAndCorrelationId() {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                "U1",
                "n/a",
                List.of(new SimpleGrantedAuthority("GROUP_TA Admin"))
        ));
        MDC.put(RestClientConfig.CORRELATION_ID_MDC_KEY, "corr-1");
        var service = new AuditService(repository, Clock.fixed(NOW, ZoneOffset.UTC));
        var captor = ArgumentCaptor.forClass(AuditEventEntity.class);

        service.record(
                AuditEventType.TASK,
                AuditResult.SUCCESS,
                "approved",
                AuditContext.task("MSMod", 2, "proc-1", "task-1", "REQ-1", "TAApprove")
        );

        verify(repository).save(captor.capture());
        assertThat(captor.getValue().getWorkflowKey()).isEqualTo("MSMod");
        assertThat(captor.getValue().getWorkflowVersion()).isEqualTo(2);
        assertThat(captor.getValue().getProcessInstanceId()).isEqualTo("proc-1");
        assertThat(captor.getValue().getTaskId()).isEqualTo("task-1");
        assertThat(captor.getValue().getBusinessKey()).isEqualTo("REQ-1");
        assertThat(captor.getValue().getActionCode()).isEqualTo("TAApprove");
        assertThat(captor.getValue().getActorUserId()).isEqualTo("U1");
        assertThat(captor.getValue().getActorGroups()).isEqualTo("GROUP_TA Admin");
        assertThat(captor.getValue().getCorrelationId()).isEqualTo("corr-1");
    }

    @Test
    void recentForBusinessKeyDelegatesToRepository() {
        var event = new AuditEventEntity();
        when(repository.findTop100ByWorkflowKeyAndBusinessKeyOrderByCreatedOnDesc("MSMod", "REQ-1"))
                .thenReturn(List.of(event));
        var service = new AuditService(repository, Clock.fixed(NOW, ZoneOffset.UTC));

        assertThat(service.recentForBusinessKey("MSMod", "REQ-1")).containsExactly(event);
        verify(repository).findTop100ByWorkflowKeyAndBusinessKeyOrderByCreatedOnDesc("MSMod", "REQ-1");
        verify(repository).findTop100ByWorkflowKeyAndBusinessKeyOrderByCreatedOnDesc(any(), any());
    }
}
