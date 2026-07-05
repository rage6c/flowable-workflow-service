package com.ocbc.infinity.workflowengine.config;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "workflow-engine")
public class WorkflowEngineProperties {

    private Security security = new Security();
    private Integration integration = new Integration();
    private Callbacks callbacks = new Callbacks();

    public Security getSecurity() {
        return security;
    }

    public void setSecurity(Security security) {
        this.security = security;
    }

    public Integration getIntegration() {
        return integration;
    }

    public void setIntegration(Integration integration) {
        this.integration = integration;
    }

    public Callbacks getCallbacks() {
        return callbacks;
    }

    public void setCallbacks(Callbacks callbacks) {
        this.callbacks = callbacks;
    }

    public static class Security {
        private Jwt jwt = new Jwt();
        private List<String> adminGroups = new ArrayList<>();

        public Jwt getJwt() {
            return jwt;
        }

        public void setJwt(Jwt jwt) {
            this.jwt = jwt;
        }

        public List<String> getAdminGroups() {
            return adminGroups;
        }

        public void setAdminGroups(List<String> adminGroups) {
            this.adminGroups = adminGroups;
        }
    }

    public static class Jwt {
        private String issuer;
        private String audience;
        private String groupsClaim = "groups";
        private String sharedSecret;
        private long keyCacheSeconds = 300;

        public String getIssuer() {
            return issuer;
        }

        public void setIssuer(String issuer) {
            this.issuer = issuer;
        }

        public String getAudience() {
            return audience;
        }

        public void setAudience(String audience) {
            this.audience = audience;
        }

        public String getGroupsClaim() {
            return groupsClaim;
        }

        public void setGroupsClaim(String groupsClaim) {
            this.groupsClaim = groupsClaim;
        }

        public String getSharedSecret() {
            return sharedSecret;
        }

        public void setSharedSecret(String sharedSecret) {
            this.sharedSecret = sharedSecret;
        }

        public long getKeyCacheSeconds() {
            return keyCacheSeconds;
        }

        public void setKeyCacheSeconds(long keyCacheSeconds) {
            this.keyCacheSeconds = keyCacheSeconds;
        }
    }

    public static class Integration {
        private BusinessService businessService = new BusinessService();
        private Mail mail = new Mail();

        public BusinessService getBusinessService() {
            return businessService;
        }

        public void setBusinessService(BusinessService businessService) {
            this.businessService = businessService;
        }

        public Mail getMail() {
            return mail;
        }

        public void setMail(Mail mail) {
            this.mail = mail;
        }
    }

    public static class BusinessService {
        private String baseUrl;
        private String serviceToken;
        private int connectTimeoutMs = 3000;
        private int readTimeoutMs = 30000;

        public String getBaseUrl() {
            return baseUrl;
        }

        public void setBaseUrl(String baseUrl) {
            this.baseUrl = baseUrl;
        }

        public String getServiceToken() {
            return serviceToken;
        }

        public void setServiceToken(String serviceToken) {
            this.serviceToken = serviceToken;
        }

        public int getConnectTimeoutMs() {
            return connectTimeoutMs;
        }

        public void setConnectTimeoutMs(int connectTimeoutMs) {
            this.connectTimeoutMs = connectTimeoutMs;
        }

        public int getReadTimeoutMs() {
            return readTimeoutMs;
        }

        public void setReadTimeoutMs(int readTimeoutMs) {
            this.readTimeoutMs = readTimeoutMs;
        }
    }

    public static class Mail {
        private String mode = "SMTP";
        private String fromAddress;
        private String taskUrlTemplate;
        private Map<String, String> groupMailboxes = new HashMap<>();

        public String getMode() {
            return mode;
        }

        public void setMode(String mode) {
            this.mode = mode;
        }

        public String getFromAddress() {
            return fromAddress;
        }

        public void setFromAddress(String fromAddress) {
            this.fromAddress = fromAddress;
        }

        public String getTaskUrlTemplate() {
            return taskUrlTemplate;
        }

        public void setTaskUrlTemplate(String taskUrlTemplate) {
            this.taskUrlTemplate = taskUrlTemplate;
        }

        public Map<String, String> getGroupMailboxes() {
            return groupMailboxes;
        }

        public void setGroupMailboxes(Map<String, String> groupMailboxes) {
            this.groupMailboxes = groupMailboxes;
        }
    }

    public static class Callbacks {
        private long defaultTimeoutSeconds = 900;
        private int maxRetryAttempts = 5;
        private long timeoutScanDelayMs = 60000;

        public long getDefaultTimeoutSeconds() {
            return defaultTimeoutSeconds;
        }

        public void setDefaultTimeoutSeconds(long defaultTimeoutSeconds) {
            this.defaultTimeoutSeconds = defaultTimeoutSeconds;
        }

        public int getMaxRetryAttempts() {
            return maxRetryAttempts;
        }

        public void setMaxRetryAttempts(int maxRetryAttempts) {
            this.maxRetryAttempts = maxRetryAttempts;
        }

        public long getTimeoutScanDelayMs() {
            return timeoutScanDelayMs;
        }

        public void setTimeoutScanDelayMs(long timeoutScanDelayMs) {
            this.timeoutScanDelayMs = timeoutScanDelayMs;
        }
    }
}
