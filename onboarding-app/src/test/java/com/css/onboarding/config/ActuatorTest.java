package com.css.onboarding.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

/** A real server on a random port: health, info, docs and the page are open without a token. */
@SpringBootTest(classes = Application.class, webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ActuatorTest {

  @Autowired TestRestTemplate http;

  @Test
  void healthIsUpWithoutDetails() {
    ResponseEntity<String> res = http.getForEntity("/actuator/health", String.class);
    assertEquals(HttpStatus.OK, res.getStatusCode());
    assertTrue(res.getBody().contains("\"status\":\"UP\""));
    assertFalse(res.getBody().contains("jdbc"), "health must not list the datasource");
  }

  @Test
  void infoNamesTheProduct() {
    ResponseEntity<String> res = http.getForEntity("/actuator/info", String.class);
    assertEquals(HttpStatus.OK, res.getStatusCode());
    assertTrue(res.getBody().contains("Onboarding"));
  }

  /** Not exposed: they do not exist on this server. 404 NOT_FOUND, with or without a token. */
  @ParameterizedTest
  @ValueSource(strings = {"env", "beans", "heapdump", "shutdown", "metrics"})
  void otherEndpointsAreNotFound(String endpoint) {
    ResponseEntity<String> res = http.getForEntity("/actuator/" + endpoint, String.class);
    assertEquals(HttpStatus.NOT_FOUND, res.getStatusCode());
    assertTrue(res.getBody().contains("\"code\":\"NOT_FOUND\""));
  }

  /** CorrelationFilter runs before security: even a 401 echoes the caller's id in header and body. */
  @Test
  void correlationIdIsEchoedOn401() {
    org.springframework.http.HttpHeaders headers = new org.springframework.http.HttpHeaders();
    headers.set("X-Correlation-Id", "ob-1234abcd");
    ResponseEntity<String> res = http.exchange("/api/me", org.springframework.http.HttpMethod.GET,
        new org.springframework.http.HttpEntity<>(headers), String.class);
    assertEquals(HttpStatus.UNAUTHORIZED, res.getStatusCode());
    assertEquals("ob-1234abcd", res.getHeaders().getFirst("X-Correlation-Id"));
    assertTrue(res.getBody().contains("\"correlationId\":\"ob-1234abcd\""));
  }

  /** A header that could forge a log line is replaced, not echoed. */
  @Test
  void unsafeCorrelationIdIsReplaced() {
    org.springframework.http.HttpHeaders headers = new org.springframework.http.HttpHeaders();
    headers.set("X-Correlation-Id", "x y\\nFAKE LOG LINE");
    ResponseEntity<String> res = http.exchange("/api/me", org.springframework.http.HttpMethod.GET,
        new org.springframework.http.HttpEntity<>(headers), String.class);
    String echoed = res.getHeaders().getFirst("X-Correlation-Id");
    assertTrue(echoed.matches("[0-9a-f-]{36}"), echoed);
  }

  @Test
  void authPageIsOursNotSpringLogin() {
    ResponseEntity<String> res = http.getForEntity("/", String.class);
    assertEquals(HttpStatus.OK, res.getStatusCode());
    assertTrue(res.getBody().contains("<h1>Onboarding</h1>"));
    assertFalse(res.getBody().contains("Please sign in"));
    assertEquals(HttpStatus.OK, http.getForEntity("/app.js", String.class).getStatusCode());
    assertEquals(HttpStatus.OK, http.getForEntity("/app.css", String.class).getStatusCode());
  }

  @Test
  void swaggerUiOpensWithoutToken() {
    assertTrue(http.getForEntity("/swagger-ui/index.html", String.class).getStatusCode().is2xxSuccessful());
  }

  @Test
  void openApiListsBothOperations() {
    String spec = http.getForObject("/v3/api-docs", String.class);
    assertTrue(spec.contains("/api/v1/onboardings"));
    assertTrue(spec.contains("/api/v1/onboardings/{id}"));
    assertTrue(spec.contains("\"409\""));
    assertTrue(spec.contains("\"404\""));
    assertTrue(spec.contains("/api/v1/onboardings/{id}/complete"));
    assertTrue(spec.contains("/api/v1/auth/login"));
    assertTrue(spec.contains("/api/me"));
    assertTrue(spec.contains("\"403\""));
    assertTrue(spec.contains("\"401\""));
    assertFalse(spec.contains("OnboardingEntity"), "the JPA entity is not a schema");
  }

  /** Error bodies come from the advice, the header from the filter: the id is sent once, not twice. */
  @Test
  void errorResponseHasOneCorrelationHeader() {
    org.springframework.http.HttpHeaders headers = new org.springframework.http.HttpHeaders();
    headers.set("X-Correlation-Id", "ob-once");
    ResponseEntity<String> res = http.exchange("/actuator/env", org.springframework.http.HttpMethod.GET,
        new org.springframework.http.HttpEntity<>(headers), String.class);
    assertEquals(HttpStatus.NOT_FOUND, res.getStatusCode());
    assertEquals(java.util.List.of("ob-once"), res.getHeaders().get("X-Correlation-Id"));
  }

  /** A Russian browser still gets English validation messages (fixed locale). */
  @Test
  void validationMessageIsEnglishForAnyBrowserLanguage() {
    org.springframework.http.HttpHeaders headers = new org.springframework.http.HttpHeaders();
    headers.setContentType(org.springframework.http.MediaType.APPLICATION_JSON);
    headers.set("Accept-Language", "ru-RU,ru;q=0.9");
    ResponseEntity<String> res = http.exchange("/api/v1/auth/login", org.springframework.http.HttpMethod.POST,
        new org.springframework.http.HttpEntity<>("{\"username\":\"\",\"password\":\"x\"}", headers), String.class);
    assertEquals(HttpStatus.BAD_REQUEST, res.getStatusCode());
    assertTrue(res.getBody().contains("must not be blank"), res.getBody());
    assertEquals(1, res.getHeaders().get("X-Correlation-Id").size());
  }
}
