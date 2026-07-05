package com.ocbc.infinity.workflowengine.audit;

public record AuditContext(
        String workflowKey,
        Integer workflowVersion,
        String processInstanceId,
        String taskId,
        String businessKey,
        String actionCode,
        String correlationId
) {
    public static AuditContext empty() {
        return new AuditContext(null, null, null, null, null, null, null);
    }

    public static AuditContext workflow(String workflowKey) {
        return new AuditContext(workflowKey, null, null, null, null, null, null);
    }

    public static AuditContext process(
            String workflowKey,
            Integer workflowVersion,
            String processInstanceId,
            String businessKey
    ) {
        return new AuditContext(workflowKey, workflowVersion, processInstanceId, null, businessKey, null, null);
    }

    public static AuditContext task(
            String workflowKey,
            Integer workflowVersion,
            String processInstanceId,
            String taskId,
            String businessKey,
            String actionCode
    ) {
        return new AuditContext(workflowKey, workflowVersion, processInstanceId, taskId, businessKey, actionCode, null);
    }

    public static AuditContext callback(CallbackDetails details) {
        return new AuditContext(
                details.workflowKey(),
                details.workflowVersion(),
                details.processInstanceId(),
                null,
                null,
                details.actionCode(),
                details.correlationId()
        );
    }

    public record CallbackDetails(
            String workflowKey,
            Integer workflowVersion,
            String processInstanceId,
            String actionCode,
            String correlationId
    ) {
    }
}
