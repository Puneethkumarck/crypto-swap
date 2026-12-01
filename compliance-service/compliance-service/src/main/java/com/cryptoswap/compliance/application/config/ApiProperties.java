package com.cryptoswap.compliance.application.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

// errorDocsUrl: the base URL of the error documentation; each ApiError links to it plus /{code}.
@ConfigurationProperties("application.api")
public record ApiProperties(String errorDocsUrl) {
}
