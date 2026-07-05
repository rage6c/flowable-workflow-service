package com.ocbc.infinity.workflowengine.config;

import java.time.Duration;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

@Configuration
public class RestClientConfig {

    @Bean
    RestClient businessRestClient(WorkflowEngineProperties properties) {
        var business = properties.getIntegration().getBusinessService();
        var requestFactory = new JdkClientHttpRequestFactory();
        requestFactory.setReadTimeout(Duration.ofMillis(business.getReadTimeoutMs()));
        return RestClient.builder()
                .baseUrl(business.getBaseUrl())
                .requestFactory(requestFactory)
                .build();
    }
}
