package com.css.onboarding.security;

import com.css.onboarding.handler.CorrelationId;
import com.css.onboarding.handler.ErrorResponse;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.access.AccessDeniedHandler;

/**
 * 401 and 403 happen in the filters, before any controller, so the advice never sees them.
 * These write the same error record as every other failure.
 */
public class JsonSecurityErrors implements AuthenticationEntryPoint, AccessDeniedHandler {

  private final ObjectMapper json;

  public JsonSecurityErrors(ObjectMapper json) {
    this.json = json;
  }

  /** No token, malformed, bad signature, expired, wrong issuer. */
  @Override
  public void commence(HttpServletRequest req, HttpServletResponse res, AuthenticationException ex)
      throws IOException {
    res.setHeader(HttpHeaders.WWW_AUTHENTICATE, "Bearer");
    write(req, res, HttpServletResponse.SC_UNAUTHORIZED, "UNAUTHENTICATED", "valid token required");
  }

  /** Valid token, role not allowed. */
  @Override
  public void handle(HttpServletRequest req, HttpServletResponse res, AccessDeniedException ex)
      throws IOException {
    write(req, res, HttpServletResponse.SC_FORBIDDEN, "FORBIDDEN", "not allowed for your role");
  }

  private void write(HttpServletRequest req, HttpServletResponse res, int status, String code, String message)
      throws IOException {
    String correlationId = CorrelationId.of(req);
    res.setStatus(status);
    res.setContentType(MediaType.APPLICATION_JSON_VALUE);
    res.setHeader(CorrelationId.HEADER, correlationId);
    json.writeValue(res.getOutputStream(), new ErrorResponse(code, message, correlationId));
  }
}
