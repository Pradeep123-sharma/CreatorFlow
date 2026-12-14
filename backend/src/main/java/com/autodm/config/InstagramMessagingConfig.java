
package com.autodm.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import java.net.http.HttpClient;
import java.time.Duration;

@Configuration
public class InstagramMessagingConfig {

    @Bean("instagramMessagingRestClient")
    public RestClient instagramMessagingRestClient(

            @Value("${meta.messaging.base-url}")
            String baseUrl,

            @Value("${meta.messaging.connect-timeout-ms}")
            int connectTimeoutMs,

            @Value("${meta.messaging.read-timeout-ms}")
            int readTimeoutMs
    ) {

        if (connectTimeoutMs <= 0 || readTimeoutMs <= 0) {
            throw new IllegalArgumentException(
                    "Messaging timeouts must be positive"
            );
        }

        HttpClient httpClient = HttpClient.newBuilder()
                .connectTimeout(
                        Duration.ofMillis(connectTimeoutMs)
                )
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();

        JdkClientHttpRequestFactory requestFactory =
                new JdkClientHttpRequestFactory(httpClient);

        requestFactory.setReadTimeout(
                Duration.ofMillis(readTimeoutMs)
        );

        return RestClient.builder()
                .baseUrl(baseUrl)
                .requestFactory(requestFactory)
                .build();
    }
}
