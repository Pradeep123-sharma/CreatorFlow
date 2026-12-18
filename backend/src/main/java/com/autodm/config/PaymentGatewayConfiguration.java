package com.autodm.config;

import com.autodm.gateway.MockPaymentGateway;
import com.autodm.gateway.PayUPaymentGateway;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Conditional;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.ObjectMapper;

import java.net.http.HttpClient;
import java.time.Duration;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(PaymentProperties.class)
public class PaymentGatewayConfiguration {

    @Bean
    @Conditional(MockPaymentsEnabledCondition.class)
    MockPaymentGateway mockPaymentGateway() {
        return new MockPaymentGateway();
    }

    @Bean("payuRestClient")
    RestClient payuRestClient(PaymentProperties properties) {
        var timeouts = properties.getPayu();
        Duration connectTimeout = validTimeout(timeouts.getConnectTimeout())
                ? timeouts.getConnectTimeout()
                : Duration.ofSeconds(3);
        Duration readTimeout = validTimeout(timeouts.getReadTimeout())
                ? timeouts.getReadTimeout()
                : Duration.ofSeconds(5);
        HttpClient httpClient = HttpClient.newBuilder()
                .connectTimeout(connectTimeout)
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(readTimeout);
        return RestClient.builder()
                .requestFactory(requestFactory)
                .build();
    }

    @Bean
    PayUPaymentGateway payuPaymentGateway(
            PaymentProperties properties,
            @Qualifier("payuRestClient") RestClient restClient,
            ObjectMapper objectMapper
    ) {
        return new PayUPaymentGateway(restClient, properties.getPayu(), objectMapper);
    }

    private static boolean validTimeout(Duration timeout) {
        return timeout != null && !timeout.isZero() && !timeout.isNegative();
    }
}
