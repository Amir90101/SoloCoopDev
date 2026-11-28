package com.css.onboarding.handler;

import io.swagger.v3.oas.annotations.media.Schema;

/** expiresIn is in seconds: 900 = 15 minutes. */
public record TokenResponse(
    String accessToken,
    @Schema(example = "Bearer") String tokenType,
    @Schema(example = "900") long expiresIn) {
}
