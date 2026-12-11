package com.css.onboarding.handler;

import com.css.onboarding.dto.ApiError;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import java.util.List;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** Who the filter says is calling. Nothing here is read from the request body. */
@RestController
@SecurityRequirement(name = "bearer")
public class MeController {

  public record MeResponse(
      @Schema(example = "nurlan") String username,
      @Schema(example = "[\"ROLE_HR\"]") List<String> authorities) {
  }

  @Operation(summary = "The user and authorities from the token on this request")
  @ApiResponse(responseCode = "200", description = "Signed in")
  @ApiResponse(responseCode = "401", description = "UNAUTHENTICATED: valid token required",
      content = @Content(schema = @Schema(implementation = ApiError.class)))
  @GetMapping(path = "/api/me", produces = MediaType.APPLICATION_JSON_VALUE)
  public MeResponse me(Authentication authentication) {
    return new MeResponse(
        authentication.getName(),
        authentication.getAuthorities().stream().map(GrantedAuthority::getAuthority).sorted().toList());
  }
}
