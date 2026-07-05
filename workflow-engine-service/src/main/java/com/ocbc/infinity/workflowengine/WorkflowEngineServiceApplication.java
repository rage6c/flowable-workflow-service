package com.ocbc.infinity.workflowengine;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class WorkflowEngineServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(WorkflowEngineServiceApplication.class, args);
    }
}
