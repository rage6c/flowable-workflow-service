package com.ocbc.infinity.workflowengine.integration;

import com.ocbc.infinity.workflowengine.config.WorkflowEngineProperties;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

@Component
public class MailNotificationClient {

    private final JavaMailSender mailSender;
    private final WorkflowEngineProperties properties;

    public MailNotificationClient(JavaMailSender mailSender, WorkflowEngineProperties properties) {
        this.mailSender = mailSender;
        this.properties = properties;
    }

    public void send(MailNotificationRequest request) {
        if (request.recipients().isEmpty()) {
            return;
        }
        var message = new SimpleMailMessage();
        message.setFrom(properties.getIntegration().getMail().getFromAddress());
        message.setTo(request.recipients().toArray(String[]::new));
        message.setSubject(request.subject());
        message.setText(request.body());
        mailSender.send(message);
    }
}
