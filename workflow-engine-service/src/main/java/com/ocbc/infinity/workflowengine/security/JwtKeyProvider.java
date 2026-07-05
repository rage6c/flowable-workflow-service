package com.ocbc.infinity.workflowengine.security;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;

import javax.crypto.spec.SecretKeySpec;

import com.ocbc.infinity.workflowengine.config.WorkflowEngineProperties;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.stereotype.Component;

@Component
public class JwtKeyProvider {

    private final JdbcTemplate jdbcTemplate;
    private final WorkflowEngineProperties properties;
    private final Clock clock;
    private volatile JwtDecoder cachedDecoder;
    private volatile Instant cacheExpiresAt = Instant.EPOCH;

    public JwtKeyProvider(JdbcTemplate jdbcTemplate, WorkflowEngineProperties properties, Clock clock) {
        this.jdbcTemplate = jdbcTemplate;
        this.properties = properties;
        this.clock = clock;
    }

    public Jwt decode(String token) {
        return currentDecoder().decode(token);
    }

    private JwtDecoder currentDecoder() {
        var now = Instant.now(clock);
        if (cachedDecoder == null || now.isAfter(cacheExpiresAt)) {
            synchronized (this) {
                if (cachedDecoder == null || now.isAfter(cacheExpiresAt)) {
                    cachedDecoder = buildDecoder(loadActiveSecret());
                    cacheExpiresAt = now.plusSeconds(properties.getSecurity().getJwt().getKeyCacheSeconds());
                }
            }
        }
        return cachedDecoder;
    }

    private JwtDecoder buildDecoder(String secret) {
        var key = new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
        var decoder = NimbusJwtDecoder.withSecretKey(key)
                .macAlgorithm(MacAlgorithm.HS256)
                .build();
        decoder.setJwtValidator(jwtValidator());
        return decoder;
    }

    private OAuth2TokenValidator<Jwt> jwtValidator() {
        var jwtProperties = properties.getSecurity().getJwt();
        var validators = new ArrayList<OAuth2TokenValidator<Jwt>>();
        if (hasText(jwtProperties.getIssuer())) {
            validators.add(JwtValidators.createDefaultWithIssuer(jwtProperties.getIssuer()));
        } else {
            validators.add(JwtValidators.createDefault());
        }
        if (hasText(jwtProperties.getAudience())) {
            validators.add(jwt -> jwt.getAudience().contains(jwtProperties.getAudience())
                    ? OAuth2TokenValidatorResult.success()
                    : OAuth2TokenValidatorResult.failure(new OAuth2Error(
                            "invalid_token",
                            "JWT audience is invalid",
                            null
                    )));
        }
        return new DelegatingOAuth2TokenValidator<>(validators);
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }

    private String loadActiveSecret() {
        try {
            var sql = """
                    SELECT TOP 1 secret_ciphertext
                    FROM wf_jwt_signing_key
                    WHERE active = 1
                      AND valid_from <= SYSUTCDATETIME()
                      AND (valid_to IS NULL OR valid_to > SYSUTCDATETIME())
                    ORDER BY valid_from DESC
                    """;
            var secrets = jdbcTemplate.query(sql, (rs, rowNum) -> rs.getString("secret_ciphertext"));
            if (!secrets.isEmpty() && secrets.getFirst() != null && !secrets.getFirst().isBlank()) {
                // Scaffold assumes this value is already decrypted by a secure DB/view layer.
                return secrets.getFirst();
            }
        } catch (DataAccessException ignored) {
            // Local development can run before the metadata table exists.
        }
        return properties.getSecurity().getJwt().getSharedSecret();
    }
}
