package com.ocbc.infinity.workflowengine.config;

import java.time.Duration;
import java.util.UUID;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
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

    @Bean
    RestClient businessRestClient(WorkflowEngineProperties properties) {
        var business = properties.getIntegration().getBusinessService();
        var requestFactory = new JdkClientHttpRequestFactory();
        requestFactory.setReadTimeout(Duration.ofMillis(business.getReadTimeoutMs()));
        return RestClient.builder()
                .baseUrl(business.getBaseUrl())
                .requestFactory(requestFactory)
                .requestInterceptor((request, body, execution) -> {
                    request.getHeaders().set(CORRELATION_ID_HEADER, correlationId());
                    var authentication = SecurityContextHolder.getContext().getAuthentication();
                    if (authentication != null && authentication.isAuthenticated()) {
                        request.getHeaders().set(ACTOR_USER_ID_HEADER, authentication.getName());
                        if (authentication instanceof JwtAuthenticationToken jwtAuthentication) {
                            request.getHeaders().setBearerAuth(jwtAuthentication.getToken().getTokenValue());
                        }
                    }
                    return execution.execute(request, body);
                })
                .build();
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
}
