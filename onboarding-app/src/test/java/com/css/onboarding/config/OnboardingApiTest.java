package com.css.onboarding.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.css.onboarding.domain.OnboardingId;
import com.css.onboarding.domain.OnboardingStatus;
import com.css.onboarding.persistence.OnboardingJpa;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.test.context.support.WithMockUser;

/** Running app + PostgreSQL + real login. The marker's path, as a test. */
@SpringBootTest(classes = Application.class, webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class OnboardingApiTest {

  @Autowired TestRestTemplate http;
  @Autowired JdbcTemplate jdbc;
  @Autowired OnboardingJpa onboardings;
  @Autowired OnboardingService service;

  @BeforeEach
  void empty() {
    jdbc.update("DELETE FROM onboarding");
  }

  private String login(String username, String password) {
    ResponseEntity<Map> res = http.postForEntity("/api/v1/auth/login",
        Map.of("username", username, "password", password), Map.class);
    assertEquals(HttpStatus.OK, res.getStatusCode());
    return (String) res.getBody().get("accessToken");
  }

  private ResponseEntity<Map> send(HttpMethod method, String path, String token, Object body) {
    HttpHeaders headers = new HttpHeaders();
    if (token != null) {
      headers.setBearerAuth(token);
    }
    return http.exchange(path, method, new HttpEntity<>(body, headers), Map.class);
  }

  private String statusInTable(String key) {
    return jdbc.queryForObject("SELECT status FROM onboarding WHERE business_key = ?", String.class, key);
  }

  @Test
  void secondPostOfSameKeyIs409AndCountStaysOne() {
    String manager = login("aliya", "manager-dev");
    ResponseEntity<Map> first = send(HttpMethod.POST, "/api/v1/onboardings", manager,
        Map.of("businessKey", "OB-7", "title", "New hire Alex"));
    assertEquals(HttpStatus.CREATED, first.getStatusCode());

    ResponseEntity<Map> read = send(HttpMethod.GET, first.getHeaders().getLocation().getPath(), manager, null);
    assertEquals(HttpStatus.OK, read.getStatusCode());
    assertEquals("PLANNED", read.getBody().get("status"));

    ResponseEntity<Map> second = send(HttpMethod.POST, "/api/v1/onboardings", manager,
        Map.of("businessKey", "OB-7", "title", "Again"));
    assertEquals(HttpStatus.CONFLICT, second.getStatusCode());
    assertEquals("DUPLICATE", second.getBody().get("code"));
    assertEquals(Set.of("code", "message", "correlationId"), second.getBody().keySet());

    assertEquals(1, onboardings.count("OB-7"));
  }

  @Test
  void anonymousCreateIs401AndNoRow() {
    ResponseEntity<Map> res = send(HttpMethod.POST, "/api/v1/onboardings", null,
        Map.of("businessKey", "OB-9", "title", "Nobody"));
    assertEquals(HttpStatus.UNAUTHORIZED, res.getStatusCode());
    assertEquals("UNAUTHENTICATED", res.getBody().get("code"));
    assertEquals(0, onboardings.count("OB-9"));
  }

  @Test
  void managerCannotCompleteHrCan() {
    String manager = login("aliya", "manager-dev");
    String hr = login("nurlan", "hr-dev");
    String id = (String) send(HttpMethod.POST, "/api/v1/onboardings", manager,
        Map.of("businessKey", "OB-8", "title", "New hire Dana")).getBody().get("id");
    String base = "/api/v1/onboardings/" + id;

    assertEquals(HttpStatus.OK, send(HttpMethod.POST, base + "/start", manager, null).getStatusCode());

    ResponseEntity<Map> denied = send(HttpMethod.POST, base + "/complete", manager, null);
    assertEquals(HttpStatus.FORBIDDEN, denied.getStatusCode());
    assertEquals("FORBIDDEN", denied.getBody().get("code"));
    assertEquals("STARTED", statusInTable("OB-8"));

    ResponseEntity<Map> done = send(HttpMethod.POST, base + "/complete", hr, null);
    assertEquals(HttpStatus.OK, done.getStatusCode());
    assertEquals("DONE", done.getBody().get("status"));
    assertEquals("DONE", statusInTable("OB-8"));
  }

  @Test
  void hrCompletingPlannedIs409AndRowUnchanged() {
    String hr = login("nurlan", "hr-dev");
    String id = (String) send(HttpMethod.POST, "/api/v1/onboardings", hr,
        Map.of("businessKey", "OB-10", "title", "Skips the checklist")).getBody().get("id");

    ResponseEntity<Map> res = send(HttpMethod.POST, "/api/v1/onboardings/" + id + "/complete", hr, null);
    assertEquals(HttpStatus.CONFLICT, res.getStatusCode());
    assertEquals("TRANSITION_NOT_ALLOWED", res.getBody().get("code"));
    assertEquals("PLANNED", statusInTable("OB-10"));
  }

  /** The second lock: even a caller that skips the URL rule cannot run complete as MANAGER. */
  @Test
  @WithMockUser(username = "aliya", roles = "MANAGER")
  void preAuthorizeBlocksManagerOnTheServiceItself() {
    OnboardingId id = OnboardingId.newId();
    service.register(id, "OB-11", "Direct call");
    service.start(id, "aliya");
    assertThrows(AccessDeniedException.class, () -> service.complete(id, "aliya"));
    assertEquals(new OnboardingStatus.Started(), onboardings.findStatus("OB-11"));
  }
}
