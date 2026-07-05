package com.ocbc.infinity.workflowengine.process;

import java.util.List;

public record CurrentActivitiesResponse(
        String processInstanceId,
        List<String> currentActivities
) {
}
