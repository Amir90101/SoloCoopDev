package com.css.onboarding.handler;

import com.css.onboarding.dto.ApiError;
import com.css.onboarding.dto.CreateOnboardingRequest;
import com.css.onboarding.dto.OnboardingResponse;
import com.css.onboarding.config.OnboardingService;
import com.css.onboarding.domain.Onboarding;
import com.css.onboarding.domain.OnboardingId;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.enums.SecuritySchemeType;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.security.SecurityScheme;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.UUID;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

/** HTTP adapter. Chooses the status; the service still inserts. */
@RestController
@SecurityScheme(name = "bearer", type = SecuritySchemeType.HTTP, scheme = "bearer", bearerFormat = "JWT")
@SecurityRequirement(name = "bearer")
@RequestMapping(path = "/api/v1/onboardings", produces = MediaType.APPLICATION_JSON_VALUE)
public class OnboardingController {

  private final OnboardingService service;

  public OnboardingController(OnboardingService service) {
    this.service = service;
  }

  @Operation(summary = "Create one onboarding in status PLANNED")
  @ApiResponse(responseCode = "201", description = "Created; Location points to the GET")
  @ApiResponse(responseCode = "400", description = "VALIDATION",
      content = @Content(schema = @Schema(implementation = ApiError.class)))
  @ApiResponse(responseCode = "401", description = "UNAUTHENTICATED: valid token required",
      content = @Content(schema = @Schema(implementation = ApiError.class)))
  @ApiResponse(responseCode = "409", description = "DUPLICATE business key",
      content = @Content(schema = @Schema(implementation = ApiError.class)))
  @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
  public ResponseEntity<OnboardingResponse> create(@Valid @RequestBody CreateOnboardingRequest body) {
    Onboarding created = service.register(OnboardingId.newId(), body.businessKey(), body.title(), body.people());
    URI location = ServletUriComponentsBuilder.fromCurrentRequest()
        .path("/{id}")
        .buildAndExpand(created.id().value())
        .toUri();
    return ResponseEntity.created(location).body(OnboardingResponse.from(created));
  }

  @Operation(summary = "Read one onboarding by its UUID")
  @ApiResponse(responseCode = "200", description = "Found")
  @ApiResponse(responseCode = "400", description = "VALIDATION: id is not a UUID",
      content = @Content(schema = @Schema(implementation = ApiError.class)))
  @ApiResponse(responseCode = "401", description = "UNAUTHENTICATED: valid token required",
      content = @Content(schema = @Schema(implementation = ApiError.class)))
  @ApiResponse(responseCode = "404", description = "NOT_FOUND",
      content = @Content(schema = @Schema(implementation = ApiError.class)))
  @GetMapping("/{id}")
  public OnboardingResponse get(@PathVariable UUID id) {
    return OnboardingResponse.from(service.get(new OnboardingId(id)));
  }

  @Operation(summary = "PLANNED -> STARTED: the new hire's first day came (MANAGER or HR)")
  @ApiResponse(responseCode = "200", description = "Status is STARTED")
  @ApiResponse(responseCode = "401", description = "UNAUTHENTICATED: valid token required",
      content = @Content(schema = @Schema(implementation = ApiError.class)))
  @ApiResponse(responseCode = "404", description = "NOT_FOUND",
      content = @Content(schema = @Schema(implementation = ApiError.class)))
  @ApiResponse(responseCode = "409", description = "TRANSITION_NOT_ALLOWED",
      content = @Content(schema = @Schema(implementation = ApiError.class)))
  @PostMapping("/{id}/start")
  public OnboardingResponse start(@PathVariable UUID id, Authentication auth) {
    return OnboardingResponse.from(service.start(new OnboardingId(id), auth.getName()));
  }

  /** The locked action. The actor is the token's subject, never a JSON field. */
  @Operation(summary = "STARTED -> DONE: HR signs off (HR only)")
  @ApiResponse(responseCode = "200", description = "Status is DONE")
  @ApiResponse(responseCode = "401", description = "UNAUTHENTICATED: valid token required",
      content = @Content(schema = @Schema(implementation = ApiError.class)))
  @ApiResponse(responseCode = "403", description = "FORBIDDEN: not allowed for your role (MANAGER)",
      content = @Content(schema = @Schema(implementation = ApiError.class)))
  @ApiResponse(responseCode = "404", description = "NOT_FOUND",
      content = @Content(schema = @Schema(implementation = ApiError.class)))
  @ApiResponse(responseCode = "409", description = "TRANSITION_NOT_ALLOWED: not started yet",
      content = @Content(schema = @Schema(implementation = ApiError.class)))
  @PostMapping("/{id}/complete")
  public OnboardingResponse complete(@PathVariable UUID id, Authentication auth) {
    return OnboardingResponse.from(service.complete(new OnboardingId(id), auth.getName()));
  }
}
