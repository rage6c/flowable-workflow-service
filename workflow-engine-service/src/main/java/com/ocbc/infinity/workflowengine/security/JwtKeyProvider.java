package com.ocbc.infinity.workflowengine.security;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;

import javax.crypto.spec.SecretKeySpec;

import com.ocbc.infinity.workflowengine.config.WorkflowEngineProperties;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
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
        return NimbusJwtDecoder.withSecretKey(key)
                .macAlgorithm(MacAlgorithm.HS256)
                .build();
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
