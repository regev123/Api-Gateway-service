package com.generic.gateway;

import com.generic.gateway.properties.GatewayProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

@SpringBootApplication
@EnableConfigurationProperties(GatewayProperties.class)
public class GenericApiGatewayApplication {

    public static void main(String[] args) {
        SpringApplication.run(GenericApiGatewayApplication.class, args);
    }
}
