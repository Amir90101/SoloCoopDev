package com.css.onboarding.handler;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;

/** The only body that carries a password. Never logged, never echoed. */
public record LoginRequest(
    @Schema(example = "nurlan", requiredMode = Schema.RequiredMode.REQUIRED) @NotBlank String username,
    @Schema(example = "hr-dev", requiredMode = Schema.RequiredMode.REQUIRED) @NotBlank String password) {

  @Override
  public String toString() {
    return "LoginRequest[username=" + username + ", password=***]";
  }
}
