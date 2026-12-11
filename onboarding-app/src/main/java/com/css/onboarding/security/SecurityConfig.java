package com.css.onboarding.security;

import static org.springframework.http.HttpMethod.GET;
import static org.springframework.http.HttpMethod.POST;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.nimbusds.jose.jwk.source.ImmutableSecret;
import java.nio.charset.StandardCharsets;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.web.SecurityFilterChain;

/** The rules table from the README, top to bottom. First match wins. */
@Configuration
@EnableMethodSecurity
public class SecurityConfig {

  static final String MANAGER = "MANAGER";
  static final String HR = "HR";

  @Bean
  SecurityFilterChain api(HttpSecurity http, JsonSecurityErrors errors) throws Exception {
    return http
        .authorizeHttpRequests(rules -> rules
            .requestMatchers(POST, "/api/v1/auth/login").permitAll()
            // Only health and info are exposed (application.yaml). Every other actuator path,
            // env, beans, heapdump, shutdown, metrics, does not exist: 404, not 401.
            .requestMatchers("/actuator/**").permitAll()
            // The auth page: exact files only, so nothing under /api opens.
            .requestMatchers(GET, "/", "/index.html", "/app.css", "/app.js", "/favicon.svg").permitAll()
            .requestMatchers("/swagger-ui.html", "/swagger-ui/**", "/v3/api-docs/**").permitAll()
            // Narrow rule before the wide one, or MANAGER could complete.
            .requestMatchers(POST, "/api/v1/onboardings/*/complete").hasRole(HR)
            .requestMatchers(GET, "/api/me").hasAnyRole(MANAGER, HR)
            .requestMatchers("/api/v1/**").hasAnyRole(MANAGER, HR)
            .anyRequest().denyAll())
        .oauth2ResourceServer(o -> o
            .jwt(j -> j.jwtAuthenticationConverter(rolesFromToken()))
            .authenticationEntryPoint(errors)
            .accessDeniedHandler(errors))
        .exceptionHandling(e -> e
            .authenticationEntryPoint(errors)
            .accessDeniedHandler(errors))
        .csrf(csrf -> csrf.disable())
        .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
        .formLogin(form -> form.disable())
        .httpBasic(basic -> basic.disable())
        .build();
  }

  /** Read "roles": ["HR"] and turn it into ROLE_HR, which hasRole("HR") looks for. */
  static JwtAuthenticationConverter rolesFromToken() {
    JwtGrantedAuthoritiesConverter roles = new JwtGrantedAuthoritiesConverter();
    roles.setAuthoritiesClaimName("roles");
    roles.setAuthorityPrefix("ROLE_");
    JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
    converter.setJwtGrantedAuthoritiesConverter(roles);
    return converter;
  }

  @Bean
  JsonSecurityErrors jsonSecurityErrors(ObjectMapper json) {
    return new JsonSecurityErrors(json);
  }

  @Bean
  PasswordEncoder passwordEncoder() {
    return PasswordEncoderFactories.createDelegatingPasswordEncoder(); // {bcrypt}
  }

  /** Laptop only. The bean hashes the classroom passwords; nothing is stored in plain text. */
  @Bean
  @Profile("dev")
  UserDetailsService devUsers(PasswordEncoder encoder) {
    return new InMemoryUserDetailsManager(
        User.withUsername("aliya").password(encoder.encode("manager-dev")).roles(MANAGER).build(),
        User.withUsername("nurlan").password(encoder.encode("hr-dev")).roles(HR).build());
  }

  /** Prod ships no dev users. Accounts arrive with a user store in a later lab. */
  @Bean
  @Profile("!dev")
  UserDetailsService noUsers() {
    return new InMemoryUserDetailsManager();
  }

  @Bean
  AuthenticationManager authenticationManager(UserDetailsService users, PasswordEncoder encoder) {
    DaoAuthenticationProvider provider = new DaoAuthenticationProvider();
    provider.setUserDetailsService(users);
    provider.setPasswordEncoder(encoder);
    return new ProviderManager(provider);
  }

  @Bean
  SecretKey jwtKey(JwtProperties jwt) {
    return new SecretKeySpec(jwt.secret().getBytes(StandardCharsets.UTF_8), "HmacSHA256");
  }

  @Bean
  JwtEncoder jwtEncoder(SecretKey key) {
    return new NimbusJwtEncoder(new ImmutableSecret<>(key));
  }

  /** Signature (HS256), expiry, and iss = onboarding. A helpdesk token fails here. */
  @Bean
  JwtDecoder jwtDecoder(SecretKey key, JwtProperties jwt) {
    NimbusJwtDecoder decoder = NimbusJwtDecoder.withSecretKey(key).macAlgorithm(MacAlgorithm.HS256).build();
    decoder.setJwtValidator(JwtValidators.createDefaultWithIssuer(jwt.issuer()));
    return decoder;
  }

  @Bean
  TokenService tokenService(JwtEncoder encoder, JwtProperties jwt) {
    return new TokenService(encoder, jwt.issuer(), jwt.lifetime());
  }
}
