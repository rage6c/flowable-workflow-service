package com.ocbc.infinity.workflowengine.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

class JwtClaimUtilsTest {

    @Test
    void stringListConvertsListClaims() {
        assertThat(JwtClaimUtils.stringList(List.of("TA Admin", 123)))
                .containsExactly("TA Admin", "123");
    }

    @Test
    void stringListSplitsCommaSeparatedClaims() {
        assertThat(JwtClaimUtils.stringList("TA Admin,WORKFLOW_ENGINE_ADMIN"))
                .containsExactly("TA Admin", "WORKFLOW_ENGINE_ADMIN");
    }

    @Test
    void stringListReturnsEmptyListForMissingClaims() {
        assertThat(JwtClaimUtils.stringList(null)).isEmpty();
        assertThat(JwtClaimUtils.stringList("")).isEmpty();
    }
}
