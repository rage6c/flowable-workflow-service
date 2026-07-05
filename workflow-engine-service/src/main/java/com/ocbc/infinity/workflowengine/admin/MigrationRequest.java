package com.ocbc.infinity.workflowengine.admin;

import java.util.List;

public record MigrationRequest(
        Integer fromVersion,
        Integer toVersion,
        List<String> processInstanceIds,
        String reason,
        boolean dryRun
) {
}
