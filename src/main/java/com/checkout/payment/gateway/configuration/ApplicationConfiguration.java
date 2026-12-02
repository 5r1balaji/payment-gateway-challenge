package com.checkout.payment.gateway.configuration;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.client.RestTemplateBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestTemplate;
import java.time.Clock;
import java.time.Duration;

@Configuration
public class ApplicationConfiguration {

  @Bean
  Clock clock() {
    return Clock.systemUTC();
  }

  @Bean
  RestTemplate bankRestTemplate(
      RestTemplateBuilder builder,
      @Value("${bank.url}") String baseUrl,
      @Value("${bank.connect-timeout-ms}") int connectTimeoutMs,
      @Value("${bank.read-timeout-ms}") int readTimeoutMs) {
    return builder
        .rootUri(baseUrl)
        .setConnectTimeout(Duration.ofMillis(connectTimeoutMs))
        .setReadTimeout(Duration.ofMillis(readTimeoutMs))
        .build();
  }
}
