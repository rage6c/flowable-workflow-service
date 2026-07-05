package com.ocbc.infinity.workflowengine.variable;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import com.ocbc.infinity.workflowengine.exception.ApiException;
import com.ocbc.infinity.workflowengine.exception.ErrorCode;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

@Component
public class VariableSanitizer {

    private static final String REDACTED = "***REDACTED***";
    private static final Set<String> PROTECTED_WRITE_VARIABLES = Set.of(
            "bypasstaapproval",
            "candidateusers",
            "candidategroups",
            "actioncode"
    );
    private static final Set<String> HIDDEN_READ_VARIABLES = Set.of(
            "bypasstaapproval"
    );
    private static final Set<String> SENSITIVE_NAME_PARTS = Set.of(
            "password",
            "secret",
            "token",
            "credential",
            "nric",
            "ssn",
            "accountnumber"
    );

    public Map<String, Object> sanitize(Map<String, Object> variables) {
        Map<String, Object> sanitized = new LinkedHashMap<>();
        variables.forEach((key, value) -> {
            if (!HIDDEN_READ_VARIABLES.contains(normalize(key))) {
                sanitized.put(key, sanitizeValue(key, value));
            }
        });
        return sanitized;
    }

    public void assertNoProtectedWrites(Map<String, Object> variables) {
        var protectedNames = variables.keySet().stream()
                .filter(name -> PROTECTED_WRITE_VARIABLES.contains(normalize(name)))
                .toList();
        if (!protectedNames.isEmpty()) {
            throw new ApiException(
                    ErrorCode.TASK_ACTION_NOT_ALLOWED,
                    HttpStatus.UNPROCESSABLE_ENTITY,
                    "Protected workflow variables cannot be updated: " + protectedNames
            );
        }
    }

    private Object sanitizeValue(String key, Object value) {
        if (isSensitiveName(key)) {
            return REDACTED;
        }
        if (value instanceof Map<?, ?> map) {
            Map<String, Object> sanitized = new LinkedHashMap<>();
            map.forEach((nestedKey, nestedValue) ->
                    sanitized.put(String.valueOf(nestedKey), sanitizeValue(String.valueOf(nestedKey), nestedValue)));
            return sanitized;
        }
        return value;
    }

    private static boolean isSensitiveName(String name) {
        var normalized = normalize(name);
        return SENSITIVE_NAME_PARTS.stream().anyMatch(normalized::contains);
    }

    private static String normalize(String name) {
        return name == null ? "" : name.replace("_", "").replace("-", "").toLowerCase(Locale.ROOT);
    }
}
