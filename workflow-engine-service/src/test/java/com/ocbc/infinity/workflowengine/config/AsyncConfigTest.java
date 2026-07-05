package com.ocbc.infinity.workflowengine.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

class AsyncConfigTest {

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
        MDC.clear();
    }

    @Test
    void asyncExecutorPropagatesSecurityContextAndMdc() throws InterruptedException {
        var authentication = new UsernamePasswordAuthenticationToken("U1", "n/a");
        SecurityContextHolder.getContext().setAuthentication(authentication);
        MDC.put(RestClientConfig.CORRELATION_ID_MDC_KEY, "corr-1");
        var executor = (ThreadPoolTaskExecutor) new AsyncConfig().getAsyncExecutor();
        var user = new AtomicReference<String>();
        var correlationId = new AtomicReference<String>();
        var latch = new CountDownLatch(1);

        executor.execute(() -> {
            user.set(SecurityContextHolder.getContext().getAuthentication().getName());
            correlationId.set(MDC.get(RestClientConfig.CORRELATION_ID_MDC_KEY));
            latch.countDown();
        });

        assertThat(latch.await(5, TimeUnit.SECONDS)).isTrue();
        assertThat(user.get()).isEqualTo("U1");
        assertThat(correlationId.get()).isEqualTo("corr-1");
        executor.shutdown();
    }
}
