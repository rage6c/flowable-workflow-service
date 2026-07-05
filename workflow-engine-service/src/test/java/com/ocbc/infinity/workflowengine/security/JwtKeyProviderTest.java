package com.ocbc.infinity.workflowengine.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Date;
import java.util.List;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.ocbc.infinity.workflowengine.config.WorkflowEngineProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentMatchers;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.security.oauth2.jwt.JwtValidationException;

@ExtendWith(MockitoExtension.class)
class JwtKeyProviderTest {

    private static final Instant NOW = Instant.parse("2026-07-05T00:00:00Z");
    private static final String SECRET = "01234567890123456789012345678901";

    @Mock
    JdbcTemplate jdbcTemplate;

    WorkflowEngineProperties properties;

    @BeforeEach
    void setUp() {
        properties = new WorkflowEngineProperties();
        properties.getSecurity().getJwt().setSharedSecret(SECRET);
        properties.getSecurity().getJwt().setIssuer("https://issuer.example");
        properties.getSecurity().getJwt().setAudience("workflow-engine-service");
        when(jdbcTemplate.query(anyString(), ArgumentMatchers.<RowMapper<String>>any())).thenReturn(List.of());
    }

    @Test
    void decodeAcceptsTokenWithConfiguredIssuerAndAudience() throws JOSEException {
        var provider = provider();

        var jwt = provider.decode(token("https://issuer.example", "workflow-engine-service"));

        assertThat(jwt.getSubject()).isEqualTo("U1");
    }

    @Test
    void decodeRejectsWrongIssuer() throws JOSEException {
        var provider = provider();

        assertThatThrownBy(() -> provider.decode(token("https://other-issuer.example", "workflow-engine-service")))
                .isInstanceOf(JwtValidationException.class);
    }

    @Test
    void decodeRejectsWrongAudience() throws JOSEException {
        var provider = provider();

        assertThatThrownBy(() -> provider.decode(token("https://issuer.example", "other-service")))
                .isInstanceOf(JwtValidationException.class)
                .hasMessageContaining("JWT audience is invalid");
    }

    private JwtKeyProvider provider() {
        return new JwtKeyProvider(jdbcTemplate, properties, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    private static String token(String issuer, String audience) throws JOSEException {
        var now = Instant.now();
        var claims = new JWTClaimsSet.Builder()
                .subject("U1")
                .issuer(issuer)
                .audience(audience)
                .issueTime(Date.from(now.minusSeconds(60)))
                .notBeforeTime(Date.from(now.minusSeconds(60)))
                .expirationTime(Date.from(now.plusSeconds(300)))
                .build();
        var signedJwt = new SignedJWT(new JWSHeader(JWSAlgorithm.HS256), claims);
        signedJwt.sign(new MACSigner(SECRET));
        return signedJwt.serialize();
    }
}
