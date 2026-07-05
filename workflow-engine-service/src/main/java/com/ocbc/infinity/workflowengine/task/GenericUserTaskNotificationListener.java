package com.ocbc.infinity.workflowengine.task;

import org.flowable.common.engine.api.delegate.event.FlowableEvent;
import org.flowable.common.engine.api.delegate.event.FlowableEventListener;
import org.flowable.common.engine.api.delegate.event.FlowableEngineEventType;
import org.flowable.common.engine.api.delegate.event.FlowableEntityEvent;
import org.flowable.task.api.Task;
import org.springframework.stereotype.Component;

@Component
public class GenericUserTaskNotificationListener implements FlowableEventListener {

    private final TaskNotificationService notificationService;

    public GenericUserTaskNotificationListener(TaskNotificationService notificationService) {
        this.notificationService = notificationService;
    }

    @Override
    public void onEvent(FlowableEvent event) {
        if (event.getType() == FlowableEngineEventType.TASK_CREATED
                && event instanceof FlowableEntityEvent entityEvent
                && entityEvent.getEntity() instanceof Task task) {
            notificationService.queueTaskCreated(task.getId());
        }
    }

    @Override
    public boolean isFailOnException() {
        return false;
    }

    @Override
    public boolean isFireOnTransactionLifecycleEvent() {
        return false;
    }

    @Override
    public String getOnTransaction() {
        return null;
    }
}
