package com.generic.gateway.configuration;

import com.generic.gateway.properties.GatewayProperties;
import io.netty.channel.ChannelOption;
import org.springframework.cloud.gateway.config.HttpClientCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
public class GatewayHttpClientConfiguration {

    @Bean
    HttpClientCustomizer gatewayHttpClientCustomizer(GatewayProperties properties) {
        GatewayProperties.Resilience resilience = properties.getResilience();

        int connectTimeoutMillis = Math.toIntExact(resilience.getConnectTimeout().toMillis());

        return httpClient -> httpClient
                .option(ChannelOption.CONNECT_TIMEOUT_MILLIS, connectTimeoutMillis)
                .responseTimeout(resilience.getResponseTimeout());
    }
}
