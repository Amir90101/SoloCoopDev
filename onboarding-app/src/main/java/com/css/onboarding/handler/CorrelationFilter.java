package com.css.onboarding.handler;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * The first filter of every request, before Spring Security.
 * Chooses one correlation id, echoes it in X-Correlation-Id and keeps it in the MDC,
 * so every log line, every error body (including 401 / 403) and the outbound POST carry the same id.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class CorrelationFilter extends OncePerRequestFilter {

  @Override
  protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain)
      throws ServletException, IOException {
    String id = CorrelationId.choose(req.getHeader(CorrelationId.HEADER));
    req.setAttribute(CorrelationId.ATTRIBUTE, id);
    res.setHeader(CorrelationId.HEADER, id);
    MDC.put(CorrelationId.MDC_KEY, id);
    try {
      chain.doFilter(req, res);
    } finally {
      MDC.remove(CorrelationId.MDC_KEY); // the thread goes back to the pool clean
    }
  }
}
