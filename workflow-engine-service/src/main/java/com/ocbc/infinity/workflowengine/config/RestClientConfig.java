package com.ocbc.infinity.workflowengine.config;

import java.time.Duration;
import java.util.UUID;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.ClientHttpRequestInterceptor;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.client.RestClient;
import org.slf4j.MDC;

@Configuration
public class RestClientConfig {

    public static final String CORRELATION_ID_HEADER = "X-Correlation-Id";
    public static final String ACTOR_USER_ID_HEADER = "X-Actor-User-Id";
    public static final String CORRELATION_ID_MDC_KEY = "correlationId";
    public static final String SYSTEM_ACTOR_USER_ID = "workflow-engine-service";

    @Bean
    RestClient businessRestClient(WorkflowEngineProperties properties) {
        var business = properties.getIntegration().getBusinessService();
        var requestFactory = new JdkClientHttpRequestFactory();
        requestFactory.setReadTimeout(Duration.ofMillis(business.getReadTimeoutMs()));
        return RestClient.builder()
                .baseUrl(business.getBaseUrl())
                .requestFactory(requestFactory)
                .requestInterceptor(outboundContextInterceptor(business))
                .build();
    }

    ClientHttpRequestInterceptor outboundContextInterceptor(WorkflowEngineProperties.BusinessService business) {
        return (request, body, execution) -> {
            request.getHeaders().set(CORRELATION_ID_HEADER, correlationId());
            var authentication = SecurityContextHolder.getContext().getAuthentication();
            if (authentication != null && authentication.isAuthenticated()) {
                request.getHeaders().set(ACTOR_USER_ID_HEADER, authentication.getName());
                if (authentication instanceof JwtAuthenticationToken jwtAuthentication) {
                    request.getHeaders().setBearerAuth(jwtAuthentication.getToken().getTokenValue());
                }
            } else if (hasText(business.getServiceToken())) {
                request.getHeaders().set(ACTOR_USER_ID_HEADER, SYSTEM_ACTOR_USER_ID);
                request.getHeaders().setBearerAuth(business.getServiceToken());
            }
            return execution.execute(request, body);
        };
    }

    private static String correlationId() {
        var existing = MDC.get(CORRELATION_ID_MDC_KEY);
        if (existing != null && !existing.isBlank()) {
            return existing;
        }
        var generated = UUID.randomUUID().toString();
        MDC.put(CORRELATION_ID_MDC_KEY, generated);
        return generated;
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }
}
