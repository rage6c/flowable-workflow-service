package com.ocbc.infinity.workflowengine.integration;

import java.util.List;
import java.util.Map;

public record MailNotificationRequest(
        List<String> recipients,
        String subject,
        String body,
        Map<String, Object> payload
) {
}
