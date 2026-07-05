package com.ocbc.infinity.workflowengine.identity;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

class CandidateResolverTest {

    @Test
    void mergeUsersKeepsOrderAndRemovesDuplicates() {
        var resolver = new CandidateResolver();

        var result = resolver.mergeUsers(List.of("TA1", "TA2"), List.of("TA2", "ITSO1"));

        assertThat(result).containsExactly("TA1", "TA2", "ITSO1");
    }
}
