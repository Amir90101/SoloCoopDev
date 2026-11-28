package com.css.onboarding.handler;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.emptyString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.css.onboarding.config.Application;
import com.css.onboarding.config.OnboardingService;
import com.css.onboarding.domain.Onboarding;
import com.css.onboarding.domain.OnboardingId;
import com.css.onboarding.domain.OnboardingStatus;
import com.css.onboarding.security.SecurityConfig;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** The README rules table, row by row. Filters on; the service is a mock. */
@WebMvcTest(controllers = {OnboardingController.class, AuthController.class, MeController.class})
@ContextConfiguration(classes = Application.class)
@Import(SecurityConfig.class)
class SecurityRulesTest {

  private static final UUID ID = UUID.fromString("6b8ef0a2-1111-4222-8333-444455556666");
  private static final String COMPLETE = "/api/v1/onboardings/" + ID + "/complete";

  @Autowired MockMvc mvc;
  @MockitoBean OnboardingService service;

  private static JwtRequestPostProcessor as(String user, String role) {
    return jwt().jwt(j -> j.subject(user)).authorities(new SimpleGrantedAuthority("ROLE_" + role));
  }

  @Test
  void noTokenIs401AndServiceNotCalled() throws Exception {
    mvc.perform(get("/api/v1/onboardings/" + ID).header("X-Correlation-Id", "ob-401"))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"))
        .andExpect(jsonPath("$.message").value("valid token required"))
        .andExpect(jsonPath("$.correlationId").value("ob-401"));
    verifyNoInteractions(service);
  }

  @Test
  void noTokenOnCreateIs401NotCreated() throws Exception {
    mvc.perform(post("/api/v1/onboardings").contentType(MediaType.APPLICATION_JSON)
            .content("{\"businessKey\":\"OB-7\",\"title\":\"Alex\"}"))
        .andExpect(status().isUnauthorized());
    verifyNoInteractions(service);
  }

  @Test
  void garbageTokenIs401() throws Exception {
    mvc.perform(get("/api/v1/onboardings/" + ID).header("Authorization", "Bearer hello"))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
    verifyNoInteractions(service);
  }

  @Test
  void managerOnCompleteIs403AndServiceNotCalled() throws Exception {
    mvc.perform(post(COMPLETE).with(as("aliya", "MANAGER")).header("X-Correlation-Id", "ob-403"))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("FORBIDDEN"))
        .andExpect(jsonPath("$.message").value("not allowed for your role"))
        .andExpect(jsonPath("$.correlationId").value("ob-403"));
    verifyNoInteractions(service);
  }

  @Test
  void hrOnCompleteSucceedsAndActorIsTokenSubject() throws Exception {
    OnboardingId id = new OnboardingId(ID);
    when(service.complete(eq(id), eq("nurlan")))
        .thenReturn(new Onboarding(id, "OB-7", new OnboardingStatus.Done(), "Alex"));
    mvc.perform(post(COMPLETE).with(as("nurlan", "HR"))
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"actor\":\"someone-else\",\"role\":\"HR\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("DONE"));
    verify(service).complete(id, "nurlan");
  }

  @Test
  void managerMayReadAndStart() throws Exception {
    OnboardingId id = new OnboardingId(ID);
    when(service.get(id)).thenReturn(new Onboarding(id, "OB-7", new OnboardingStatus.Planned(), "Alex"));
    when(service.start(eq(id), any()))
        .thenReturn(new Onboarding(id, "OB-7", new OnboardingStatus.Started(), "Alex"));
    mvc.perform(get("/api/v1/onboardings/" + ID).with(as("aliya", "MANAGER")))
        .andExpect(status().isOk());
    mvc.perform(post("/api/v1/onboardings/" + ID + "/start").with(as("aliya", "MANAGER")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("STARTED"));
    verify(service).start(id, "aliya");
  }

  @Test
  void unknownRoleIs403() throws Exception {
    mvc.perform(get("/api/v1/onboardings/" + ID).with(as("guest", "INTERN")))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("FORBIDDEN"));
  }

  @Test
  void meReturnsTokenUserAndAuthorities() throws Exception {
    mvc.perform(get("/api/me").with(as("nurlan", "HR")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.username").value("nurlan"))
        .andExpect(jsonPath("$.authorities", contains("ROLE_HR")));
  }

  @Test
  void meWithoutTokenIs401() throws Exception {
    mvc.perform(get("/api/me"))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
  }

  @Test
  void loginReturnsBearerTokenFor15Minutes() throws Exception {
    mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
            .content("{\"username\":\"nurlan\",\"password\":\"hr-dev\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.accessToken", not(emptyString())))
        .andExpect(jsonPath("$.tokenType").value("Bearer"))
        .andExpect(jsonPath("$.expiresIn").value(900));
  }

  @ParameterizedTest(name = "{0} / {1}")
  @CsvSource({"nurlan, wrong-password", "nobody, hr-dev"})
  void badLoginIsOne401Message(String username, String password) throws Exception {
    mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
            .content("{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}"))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"))
        .andExpect(jsonPath("$.message").value("bad username or password"))
        .andExpect(jsonPath("$.accessToken").doesNotExist());
  }

  @Test
  void blankLoginIs400() throws Exception {
    mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
            .content("{\"username\":\"nurlan\",\"password\":\"\"}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("VALIDATION"))
        .andExpect(jsonPath("$.message").value("password must not be blank"));
  }

  @Test
  void unauthorizedCarriesBearerChallenge() throws Exception {
    mvc.perform(get("/api/me"))
        .andExpect(header().string("WWW-Authenticate", "Bearer"));
  }
}
