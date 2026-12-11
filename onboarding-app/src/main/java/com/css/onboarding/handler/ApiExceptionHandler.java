package com.css.onboarding.handler;

import com.css.onboarding.dto.ApiError;
import com.css.onboarding.domain.DuplicateOnboarding;
import com.css.onboarding.domain.OnboardingNotFound;
import com.css.onboarding.domain.TransitionNotAllowed;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Comparator;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.validation.FieldError;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

/** The only place that knows 400, 404, 409, 415 and 500. */
@RestControllerAdvice
public class ApiExceptionHandler {

  private static final System.Logger LOG = System.getLogger("api");

  @ExceptionHandler(MethodArgumentNotValidException.class)
  ResponseEntity<ApiError> invalidBody(MethodArgumentNotValidException ex, HttpServletRequest req) {
    String message = ex.getBindingResult().getFieldErrors().stream()
        .sorted(Comparator.comparing(FieldError::getField))
        .map(e -> words(e.getField()) + " " + e.getDefaultMessage())
        .collect(Collectors.joining("; "));
    return error(HttpStatus.BAD_REQUEST, "VALIDATION", message, req);
  }

  @ExceptionHandler(MethodArgumentTypeMismatchException.class)
  ResponseEntity<ApiError> badPathVariable(MethodArgumentTypeMismatchException ex, HttpServletRequest req) {
    return error(HttpStatus.BAD_REQUEST, "VALIDATION", ex.getName() + " must be a UUID", req);
  }

  /** Broken JSON, or a field of the wrong type (startDate that is not yyyy-MM-dd). */
  @ExceptionHandler(HttpMessageNotReadableException.class)
  ResponseEntity<ApiError> notJson(HttpMessageNotReadableException ex, HttpServletRequest req) {
    if (ex.getCause() instanceof com.fasterxml.jackson.databind.exc.InvalidFormatException bad
        && !bad.getPath().isEmpty()) {
      String field = words(bad.getPath().get(bad.getPath().size() - 1).getFieldName());
      String expected = bad.getTargetType() == java.time.LocalDate.class ? "a date (yyyy-MM-dd)" : "valid";
      return error(HttpStatus.BAD_REQUEST, "VALIDATION", field + " must be " + expected, req);
    }
    return error(HttpStatus.BAD_REQUEST, "VALIDATION", "body must be JSON", req);
  }

  @ExceptionHandler(OnboardingNotFound.class)
  ResponseEntity<ApiError> notFound(OnboardingNotFound ex, HttpServletRequest req) {
    return error(HttpStatus.NOT_FOUND, "NOT_FOUND", ex.getMessage(), req);
  }

  /** Unknown path, including actuator endpoints that are not exposed. */
  @ExceptionHandler(NoResourceFoundException.class)
  ResponseEntity<ApiError> noRoute(HttpServletRequest req) {
    return error(HttpStatus.NOT_FOUND, "NOT_FOUND", "no such resource", req);
  }

  @ExceptionHandler(DuplicateOnboarding.class)
  ResponseEntity<ApiError> duplicate(DuplicateOnboarding ex, HttpServletRequest req) {
    return error(HttpStatus.CONFLICT, "DUPLICATE", ex.getMessage(), req);
  }

  /** The status table forbids the move. The row is unchanged. */
  @ExceptionHandler(TransitionNotAllowed.class)
  ResponseEntity<ApiError> transition(TransitionNotAllowed ex, HttpServletRequest req) {
    return error(HttpStatus.CONFLICT, "TRANSITION_NOT_ALLOWED", ex.getMessage(), req);
  }

  /** Login only: unknown user and wrong password share one message. */
  @ExceptionHandler(AuthenticationException.class)
  ResponseEntity<ApiError> badLogin(HttpServletRequest req) {
    return error(HttpStatus.UNAUTHORIZED, "UNAUTHENTICATED", "bad username or password", req);
  }

  /** @PreAuthorize on the service: the second lock, same role as the URL rule. */
  @ExceptionHandler(AccessDeniedException.class)
  ResponseEntity<ApiError> denied(HttpServletRequest req) {
    return error(HttpStatus.FORBIDDEN, "FORBIDDEN", "not allowed for your role", req);
  }

  @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
  ResponseEntity<ApiError> unsupported(HttpServletRequest req) {
    return error(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "UNSUPPORTED", "content type must be application/json", req);
  }

  @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
  ResponseEntity<ApiError> wrongMethod(HttpRequestMethodNotSupportedException ex, HttpServletRequest req) {
    return error(HttpStatus.METHOD_NOT_ALLOWED, "METHOD_NOT_ALLOWED", ex.getMethod() + " is not supported", req);
  }

  /** A bug we did not map. The text goes to the log, never to the body. */
  @ExceptionHandler(Exception.class)
  ResponseEntity<ApiError> unexpected(Exception ex, HttpServletRequest req) {
    String correlationId = CorrelationId.of(req);
    LOG.log(System.Logger.Level.ERROR, "unexpected error, correlationId=" + correlationId, ex);
    return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
        .body(new ApiError("INTERNAL", "unexpected error", correlationId));
  }

  /** The X-Correlation-Id header is already set by CorrelationFilter; adding it here would send it twice. */
  private static ResponseEntity<ApiError> error(
      HttpStatus status, String code, String message, HttpServletRequest req) {
    String correlationId = CorrelationId.of(req);
    return ResponseEntity.status(status)
        .body(new ApiError(code, message, correlationId));
  }

  /** businessKey -> "business key", so the message reads like the README. */
  private static String words(String field) {
    return field.replaceAll("([a-z])([A-Z])", "$1 $2").toLowerCase();
  }
}
