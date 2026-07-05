package com.ocbc.infinity.workflowengine.callback;

import java.time.Instant;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface CallbackCorrelationRepository extends JpaRepository<CallbackCorrelationEntity, String> {

    List<CallbackCorrelationEntity> findTop100ByStatusAndExpiresOnBeforeOrderByExpiresOnAsc(
            CallbackStatus status,
            Instant expiresOn
    );
}
