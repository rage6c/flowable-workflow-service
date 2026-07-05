package com.ocbc.infinity.workflowengine.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.http.HttpHeaders;
import org.springframework.http.client.ClientHttpRequest;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.security.core.context.SecurityContextHolder;

class RestClientConfigTest {

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
        MDC.clear();
    }

    @Test
    void outboundContextInterceptorUsesServiceTokenWhenNoUserJwtExists() throws java.io.IOException {
        var business = new WorkflowEngineProperties.BusinessService();
        business.setServiceToken("service-token");
        MDC.put(RestClientConfig.CORRELATION_ID_MDC_KEY, "corr-1");
        var request = mock(ClientHttpRequest.class);
        var response = mock(ClientHttpResponse.class);
        var headers = new HttpHeaders();
        when(request.getHeaders()).thenReturn(headers);

        new RestClientConfig().outboundContextInterceptor(business)
                .intercept(request, new byte[0], (incomingRequest, body) -> response);

        assertThat(headers.getFirst(RestClientConfig.CORRELATION_ID_HEADER)).isEqualTo("corr-1");
        assertThat(headers.getFirst(RestClientConfig.ACTOR_USER_ID_HEADER)).isEqualTo(RestClientConfig.SYSTEM_ACTOR_USER_ID);
        assertThat(headers.getFirst(HttpHeaders.AUTHORIZATION)).isEqualTo("Bearer service-token");
    }
}
