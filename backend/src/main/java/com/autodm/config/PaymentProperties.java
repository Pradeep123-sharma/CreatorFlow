package com.autodm.config;

import com.autodm.enums.PaymentProviderMode;
import com.autodm.enums.PayuEnvironment;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

@ConfigurationProperties(prefix = "app.payment")
public class PaymentProperties {

    private PaymentProviderMode provider = PaymentProviderMode.DISABLED;
    private Mock mock = new Mock();
    private Payu payu = new Payu();
    private Reconciliation reconciliation = new Reconciliation();

    public PaymentProviderMode getProvider() {
        return provider;
    }

    public void setProvider(PaymentProviderMode provider) {
        this.provider = provider == null ? PaymentProviderMode.DISABLED : provider;
    }

    public boolean isMockEnabled() {
        return mock != null && mock.isEnabled();
    }

    public void setMockEnabled(boolean enabled) {
        if (this.mock == null) {
            this.mock = new Mock();
        }
        this.mock.setEnabled(enabled);
    }

    public Mock getMock() {
        return mock;
    }

    public void setMock(Mock mock) {
        this.mock = mock == null ? new Mock() : mock;
    }

    public Payu getPayu() {
        return payu;
    }

    public void setPayu(Payu payu) {
        this.payu = payu == null ? new Payu() : payu;
    }

    public Reconciliation getReconciliation() {
        return reconciliation;
    }

    public void setReconciliation(Reconciliation reconciliation) {
        this.reconciliation = reconciliation == null ? new Reconciliation() : reconciliation;
    }

    public static class Reconciliation {

        private boolean enabled;
        private int batchSize = 20;
        private Duration minAge = Duration.ofMinutes(1);
        private Duration pendingTimeout = Duration.ofMinutes(30);

        public boolean isEnabled() {
            return enabled;
        }

        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }

        public int getBatchSize() {
            return batchSize;
        }

        public void setBatchSize(int batchSize) {
            this.batchSize = batchSize > 0 ? Math.min(batchSize, 100) : 20;
        }

        public Duration getMinAge() {
            return minAge;
        }

        public void setMinAge(Duration minAge) {
            this.minAge = minAge == null || minAge.isNegative() ? Duration.ofMinutes(1) : minAge;
        }

        public Duration getPendingTimeout() {
            return pendingTimeout;
        }

        public void setPendingTimeout(Duration pendingTimeout) {
            this.pendingTimeout = pendingTimeout == null || pendingTimeout.isZero() || pendingTimeout.isNegative()
                    ? Duration.ofMinutes(30)
                    : pendingTimeout;
        }
    }

    public static class Mock {

        private boolean enabled;

        public boolean isEnabled() {
            return enabled;
        }

        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }
    }

    public static class Payu {

        private PayuEnvironment environment = PayuEnvironment.TEST;
        private String testKey = "";
        private String testSalt = "";
        private String productionKey = "";
        private String productionSalt = "";
        private String testSuccessUrl = "";
        private String testFailureUrl = "";
        private String productionSuccessUrl = "";
        private String productionFailureUrl = "";
        private Duration connectTimeout = Duration.ofSeconds(3);
        private Duration readTimeout = Duration.ofSeconds(5);
        private int verifyMaxAttempts = 3;
        private Duration verifyRetryBackoff = Duration.ofMillis(200);

        public PayuEnvironment getEnvironment() {
            return environment;
        }

        public void setEnvironment(PayuEnvironment environment) {
            this.environment = environment;
        }

        public String getTestKey() {
            return testKey;
        }

        public void setTestKey(String testKey) {
            this.testKey = testKey;
        }

        public String getTestSalt() {
            return testSalt;
        }

        public void setTestSalt(String testSalt) {
            this.testSalt = testSalt;
        }

        public String getProductionKey() {
            return productionKey;
        }

        public void setProductionKey(String productionKey) {
            this.productionKey = productionKey;
        }

        public String getProductionSalt() {
            return productionSalt;
        }

        public void setProductionSalt(String productionSalt) {
            this.productionSalt = productionSalt;
        }

        public String getTestSuccessUrl() {
            return testSuccessUrl;
        }

        public void setTestSuccessUrl(String testSuccessUrl) {
            this.testSuccessUrl = testSuccessUrl;
        }

        public String getTestFailureUrl() {
            return testFailureUrl;
        }

        public void setTestFailureUrl(String testFailureUrl) {
            this.testFailureUrl = testFailureUrl;
        }

        public String getProductionSuccessUrl() {
            return productionSuccessUrl;
        }

        public void setProductionSuccessUrl(String productionSuccessUrl) {
            this.productionSuccessUrl = productionSuccessUrl;
        }

        public String getProductionFailureUrl() {
            return productionFailureUrl;
        }

        public void setProductionFailureUrl(String productionFailureUrl) {
            this.productionFailureUrl = productionFailureUrl;
        }

        public Duration getConnectTimeout() {
            return connectTimeout;
        }

        public void setConnectTimeout(Duration connectTimeout) {
            this.connectTimeout = connectTimeout == null ? Duration.ofSeconds(3) : connectTimeout;
        }

        public Duration getReadTimeout() {
            return readTimeout;
        }

        public void setReadTimeout(Duration readTimeout) {
            this.readTimeout = readTimeout == null ? Duration.ofSeconds(5) : readTimeout;
        }

        public int getVerifyMaxAttempts() {
            return verifyMaxAttempts;
        }

        public void setVerifyMaxAttempts(int verifyMaxAttempts) {
            this.verifyMaxAttempts = verifyMaxAttempts < 1 ? 1 : Math.min(verifyMaxAttempts, 5);
        }

        public Duration getVerifyRetryBackoff() {
            return verifyRetryBackoff;
        }

        public void setVerifyRetryBackoff(Duration verifyRetryBackoff) {
            if (verifyRetryBackoff == null || verifyRetryBackoff.isNegative()) {
                this.verifyRetryBackoff = Duration.ofMillis(200);
            } else {
                this.verifyRetryBackoff = verifyRetryBackoff;
            }
        }

        public String merchantKey() {
            return merchantKey(environment);
        }

        public String merchantKey(PayuEnvironment targetEnvironment) {
            return targetEnvironment == PayuEnvironment.PRODUCTION ? productionKey : testKey;
        }

        public String merchantSalt() {
            return merchantSalt(environment);
        }

        public String merchantSalt(PayuEnvironment targetEnvironment) {
            return targetEnvironment == PayuEnvironment.PRODUCTION ? productionSalt : testSalt;
        }

        public String successUrl() {
            return successUrl(environment);
        }

        public String successUrl(PayuEnvironment targetEnvironment) {
            return targetEnvironment == PayuEnvironment.PRODUCTION ? productionSuccessUrl : testSuccessUrl;
        }

        public String failureUrl() {
            return failureUrl(environment);
        }

        public String failureUrl(PayuEnvironment targetEnvironment) {
            return targetEnvironment == PayuEnvironment.PRODUCTION ? productionFailureUrl : testFailureUrl;
        }
    }
}
