package com.css.onboarding.client;

import java.net.URI;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** app.downstream.* from yaml (dev) or APP_DOWNSTREAM_BASEURL (prod). Java holds no URL literal. */
@ConfigurationProperties(prefix = "app.downstream")
public record DownstreamProperties(URI baseUrl, Duration timeout) {
}
