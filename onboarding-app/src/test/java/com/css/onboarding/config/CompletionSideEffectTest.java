package com.css.onboarding.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import com.css.onboarding.domain.CompletionNotifier;
import com.css.onboarding.domain.DownstreamUnavailable;
import java.util.Map;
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
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/**
 * README "Downstream", locked: the call is a side effect after commit.
 * The IT access service times out -> the row is DONE, HR sees 200 DONE, one POST, no 503.
 */
@SpringBootTest(classes = Application.class, webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class CompletionSideEffectTest {

  @Autowired TestRestTemplate http;
  @Autowired JdbcTemplate jdbc;
  @MockitoBean CompletionNotifier notifier;

  @BeforeEach
  void empty() {
    jdbc.update("DELETE FROM onboarding");
  }

  private String login(String user, String password) {
    return (String) http.postForEntity("/api/v1/auth/login",
        Map.of("username", user, "password", password), Map.class).getBody().get("accessToken");
  }

  private ResponseEntity<Map> post(String path, String token, Object body) {
    HttpHeaders headers = new HttpHeaders();
    headers.setBearerAuth(token);
    headers.set("X-Correlation-Id", "ob-side-effect");
    return http.exchange(path, HttpMethod.POST, new HttpEntity<>(body, headers), Map.class);
  }

  private String status(String key) {
    return jdbc.queryForObject("SELECT status FROM onboarding WHERE business_key = ?", String.class, key);
  }

  @Test
  void timeoutAfterCommitKeepsDoneAndCallsOnce() {
    doThrow(new DownstreamUnavailable("downstream unavailable")).when(notifier).completed("OB-21");
    String hr = login("nurlan", "hr-dev");
    String id = (String) post("/api/v1/onboardings", hr,
        Map.of("businessKey", "OB-21", "title", "New hire Timur")).getBody().get("id");
    post("/api/v1/onboardings/" + id + "/start", hr, null);

    ResponseEntity<Map> res = post("/api/v1/onboardings/" + id + "/complete", hr, null);

    assertEquals(HttpStatus.OK, res.getStatusCode());
    assertEquals("DONE", res.getBody().get("status"));
    assertEquals("ob-side-effect", res.getHeaders().getFirst("X-Correlation-Id"));
    assertEquals("DONE", status("OB-21"));
    verify(notifier, times(1)).completed("OB-21");
  }

  @Test
  void managerIsStoppedBeforeTheServiceSoNothingIsSent() {
    String manager = login("aliya", "manager-dev");
    String id = (String) post("/api/v1/onboardings", manager,
        Map.of("businessKey", "OB-22", "title", "New hire Aruzhan")).getBody().get("id");
    post("/api/v1/onboardings/" + id + "/start", manager, null);

    assertEquals(HttpStatus.FORBIDDEN, post("/api/v1/onboardings/" + id + "/complete", manager, null).getStatusCode());
    assertEquals("STARTED", status("OB-22"));
    verify(notifier, never()).completed(any());
  }
}
