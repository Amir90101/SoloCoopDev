package com.css.onboarding.handler;

import jakarta.servlet.http.HttpServletRequest;
import java.util.UUID;
import java.util.regex.Pattern;

/** X-Correlation-Id. {@link CorrelationFilter} chooses it once; everyone else only reads it. */
public final class CorrelationId {

  public static final String HEADER = "X-Correlation-Id";
  public static final String MDC_KEY = "correlationId";
  static final String ATTRIBUTE = CorrelationId.class.getName();

  /** Letters, digits, dot, dash, underscore; 64 at most. Anything else could forge a log line. */
  private static final Pattern SAFE = Pattern.compile("[A-Za-z0-9._-]{1,64}");

  private CorrelationId() {
  }

  /** Keep the caller's id when it is safe, otherwise mint a new one. */
  static String choose(String sent) {
    if (sent != null && SAFE.matcher(sent.trim()).matches()) {
      return sent.trim();
    }
    return UUID.randomUUID().toString();
  }

  /** The id the filter chose for this request. Does not mint a second one. */
  public static String of(HttpServletRequest req) {
    Object chosen = req.getAttribute(ATTRIBUTE);
    if (chosen instanceof String id) {
      return id;
    }
    // Only reached when a test builds the context without the filter.
    String id = choose(req.getHeader(HEADER));
    req.setAttribute(ATTRIBUTE, id);
    return id;
  }
}
