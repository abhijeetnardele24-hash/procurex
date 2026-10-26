package com.procurex.common.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.embedded.tomcat.TomcatServletWebServerFactory;
import org.springframework.boot.web.server.WebServerFactoryCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Allows operators to select a supported Tomcat connector without changing the
 * application's production default. This is useful on Windows hosts where the
 * JVM's NIO selector is unavailable but the NIO2 transport is healthy.
 */
@Configuration
public class TomcatProtocolConfiguration {

    @Bean
    WebServerFactoryCustomizer<TomcatServletWebServerFactory> tomcatProtocolCustomizer(
            @Value("${procurex.server.tomcat.protocol:}") String protocol) {
        return factory -> {
            if (protocol != null && !protocol.isBlank()) {
                factory.setProtocol(protocol.trim());
            }
        };
    }
}
