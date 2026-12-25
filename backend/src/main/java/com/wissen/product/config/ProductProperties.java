package com.wissen.product.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Used once, to make the first office manager. */
@ConfigurationProperties("product")
public record ProductProperties(String firstAdminEmail, String firstAdminPassword) {
}
