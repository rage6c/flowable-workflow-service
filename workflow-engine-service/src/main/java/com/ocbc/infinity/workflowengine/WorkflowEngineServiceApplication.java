package com.ocbc.infinity.workflowengine;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@ConfigurationPropertiesScan
@EnableScheduling
public class WorkflowEngineServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(WorkflowEngineServiceApplication.class, args);
    }
}
