package com.ocbc.infinity.workflowengine.callback;

import org.springframework.data.jpa.repository.JpaRepository;

public interface CallbackCorrelationRepository extends JpaRepository<CallbackCorrelationEntity, String> {
}
