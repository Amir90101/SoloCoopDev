package com.css.onboarding.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

/** No web layer, no mocks: sign a token, then read it back with the same secret. */
class TokenServiceTest {

  private static final String SECRET = "test-secret-at-least-32-bytes-long!!";

  private static SecretKey key(String secret) {
    return new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
  }

  private static TokenService tokens(String secret, String issuer) {
    return new TokenService(new NimbusJwtEncoder(new ImmutableSecret<>(key(secret))), issuer, Duration.ofMinutes(15));
  }

  private static NimbusJwtDecoder decoder(String secret) {
    NimbusJwtDecoder decoder = NimbusJwtDecoder.withSecretKey(key(secret)).macAlgorithm(MacAlgorithm.HS256).build();
    decoder.setJwtValidator(JwtValidators.createDefaultWithIssuer("onboarding"));
    return decoder;
  }

  private static UsernamePasswordAuthenticationToken nurlan() {
    return UsernamePasswordAuthenticationToken.authenticated(
        "nurlan", null, List.of(new SimpleGrantedAuthority("ROLE_HR")));
  }

  @Test
  void issuedTokenCarriesUserRoleIssuerAndExpiry() {
    Jwt jwt = decoder(SECRET).decode(tokens(SECRET, "onboarding").issue(nurlan()));

    assertEquals("nurlan", jwt.getSubject());
    assertEquals("onboarding", jwt.getClaimAsString("iss"));
    assertEquals(List.of("HR"), jwt.getClaimAsStringList("roles"));
    assertEquals("HS256", jwt.getHeaders().get("alg"));
    assertTrue(jwt.getExpiresAt().isAfter(Instant.now()));
    assertEquals(Duration.ofMinutes(15), Duration.between(jwt.getIssuedAt(), jwt.getExpiresAt()));
    assertFalse(jwt.getClaims().containsKey("password"));
  }

  @Test
  void expiresInIs900Seconds() {
    assertEquals(900, tokens(SECRET, "onboarding").lifetimeSeconds());
  }

  @Test
  void otherSecretIsRejected() {
    String token = tokens("another-secret-also-32-bytes-long!!!", "onboarding").issue(nurlan());
    assertThrows(JwtException.class, () -> decoder(SECRET).decode(token));
  }

  @Test
  void otherIssuerIsRejected() {
    String token = tokens(SECRET, "helpdesk").issue(nurlan());
    assertThrows(JwtException.class, () -> decoder(SECRET).decode(token));
  }

  @Test
  void shortSecretFailsAtStartup() {
    assertThrows(IllegalArgumentException.class,
        () -> new JwtProperties("secret", "onboarding", Duration.ofMinutes(15)));
  }
}
