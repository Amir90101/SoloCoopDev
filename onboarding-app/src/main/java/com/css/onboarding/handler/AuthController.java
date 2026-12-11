package com.css.onboarding.handler;

import com.css.onboarding.dto.ApiError;
import com.css.onboarding.dto.LoginRequest;
import com.css.onboarding.dto.TokenResponse;
import com.css.onboarding.security.TokenService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Password in, signed 15-minute token out. A bad login is one 401 for both cases. */
@RestController
@RequestMapping(path = "/api/v1/auth", produces = MediaType.APPLICATION_JSON_VALUE)
public class AuthController {

  private final AuthenticationManager auth;
  private final TokenService tokens;

  public AuthController(AuthenticationManager auth, TokenService tokens) {
    this.auth = auth;
    this.tokens = tokens;
  }

  @Operation(summary = "Log in with a dev user and get a Bearer token")
  @ApiResponse(responseCode = "200", description = "accessToken, tokenType Bearer, expiresIn 900")
  @ApiResponse(responseCode = "400", description = "VALIDATION: username or password blank",
      content = @Content(schema = @Schema(implementation = ApiError.class)))
  @ApiResponse(responseCode = "401", description = "UNAUTHENTICATED: bad username or password",
      content = @Content(schema = @Schema(implementation = ApiError.class)))
  @PostMapping(path = "/login", consumes = MediaType.APPLICATION_JSON_VALUE)
  public TokenResponse login(@Valid @RequestBody LoginRequest body) {
    Authentication user = auth.authenticate(
        UsernamePasswordAuthenticationToken.unauthenticated(body.username(), body.password()));
    return new TokenResponse(tokens.issue(user), "Bearer", tokens.lifetimeSeconds());
  }
}
