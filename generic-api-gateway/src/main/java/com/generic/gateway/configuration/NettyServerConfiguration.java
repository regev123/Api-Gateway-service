package com.generic.gateway.configuration;

import com.generic.gateway.properties.GatewayProperties;
import org.springframework.boot.web.embedded.netty.NettyReactiveWebServerFactory;
import org.springframework.boot.web.server.WebServerFactoryCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
public class NettyServerConfiguration {

    @Bean
    WebServerFactoryCustomizer<NettyReactiveWebServerFactory> nettyRequestDecoderCustomizer(
            GatewayProperties properties) {
        GatewayProperties.Server server = properties.getServer();

        int maxInitialLineLength = Math.toIntExact(server.getMaxInitialLineLength().toBytes());
        int maxHeaderSize = Math.toIntExact(server.getMaxHeaderSize().toBytes());

        return factory -> factory.addServerCustomizers(httpServer -> httpServer.httpRequestDecoder(
                decoder -> decoder
                        .maxInitialLineLength(maxInitialLineLength)
                        .maxHeaderSize(maxHeaderSize)));
    }
}
