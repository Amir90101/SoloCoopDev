package com.css.onboarding.security;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;

/** Writes the pass: iss, sub, iat, exp, roles. Signed HS256. No password, no personal data. */
public class TokenService {

  private static final String ROLE_PREFIX = "ROLE_";

  private final JwtEncoder encoder;
  private final String issuer;
  private final Duration lifetime;

  public TokenService(JwtEncoder encoder, String issuer, Duration lifetime) {
    this.encoder = encoder;
    this.issuer = issuer;
    this.lifetime = lifetime;
  }

  public String issue(Authentication user) {
    Instant now = Instant.now();
    List<String> roles = user.getAuthorities().stream()
        .map(GrantedAuthority::getAuthority)                       // "ROLE_HR"
        .filter(a -> a.startsWith(ROLE_PREFIX))
        .map(a -> a.substring(ROLE_PREFIX.length()))               // "HR"
        .toList();
    JwtClaimsSet claims = JwtClaimsSet.builder()
        .issuer(issuer)
        .subject(user.getName())
        .issuedAt(now)
        .expiresAt(now.plus(lifetime))
        .claim("roles", roles)
        .build();
    JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
    return encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
  }

  /** expiresIn in the login response, in seconds (900 for 15 minutes). */
  public long lifetimeSeconds() {
    return lifetime.toSeconds();
  }
}
