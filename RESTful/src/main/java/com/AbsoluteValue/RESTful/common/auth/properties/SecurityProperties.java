package com.AbsoluteValue.RESTful.common.auth.properties;

import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "security.cors")
public record SecurityProperties(List<String> allowedOrigins) {

    public SecurityProperties {
        if (allowedOrigins == null) {
            allowedOrigins = List.of();
        } else {
            allowedOrigins = List.copyOf(allowedOrigins);
        }
    }
}
