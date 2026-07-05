package com.ocbc.infinity.workflowengine.config;

import java.util.ArrayList;

import com.ocbc.infinity.workflowengine.task.GenericUserTaskNotificationListener;
import org.flowable.common.engine.api.delegate.event.FlowableEventListener;
import org.flowable.spring.SpringProcessEngineConfiguration;
import org.flowable.spring.boot.EngineConfigurationConfigurer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class FlowableNotificationConfig {

    @Bean
    EngineConfigurationConfigurer<SpringProcessEngineConfiguration> userTaskNotificationEventConfigurer(
            GenericUserTaskNotificationListener listener
    ) {
        return configuration -> {
            var listeners = new ArrayList<FlowableEventListener>();
            if (configuration.getEventListeners() != null) {
                listeners.addAll(configuration.getEventListeners());
            }
            listeners.add(listener);
            configuration.setEventListeners(listeners);
        };
    }
}
