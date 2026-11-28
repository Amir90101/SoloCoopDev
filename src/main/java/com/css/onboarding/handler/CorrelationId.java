package com.css.onboarding.handler;

import jakarta.servlet.http.HttpServletRequest;
import java.util.UUID;

/** X-Correlation-Id: repeat the caller's id, mint one if it is missing or blank. */
public final class CorrelationId {

  public static final String HEADER = "X-Correlation-Id";

  private CorrelationId() {
  }

  public static String of(HttpServletRequest req) {
    String sent = req.getHeader(HEADER);
    return sent == null || sent.isBlank() ? UUID.randomUUID().toString() : sent.trim();
  }
}
