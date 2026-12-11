package com.css.onboarding.dto;

import com.css.onboarding.domain.OnboardingPeople;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

/**
 * POST body. Validation lives here, not in domain.
 * businessKey and title are required (Lab 4). The people fields came with V2 and are optional,
 * so an old client that sends only businessKey and title still gets 201 (backward compatible, still /v1).
 */
public record CreateOnboardingRequest(
    @Schema(example = "OB-7", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotBlank String businessKey,
    @Schema(example = "Backend developer onboarding", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotBlank @Size(max = 120) String title,
    @Schema(example = "Alex Kim") @Size(max = 120) String newHire,
    @Schema(example = "Backend developer") @Size(max = 120) String position,
    @Schema(example = "Engineering") @Size(max = 120) String department,
    @Schema(example = "2026-12-14", type = "string", format = "date") LocalDate startDate,
    @Schema(example = "Dana Lee") @Size(max = 120) String mentor,
    @Schema(example = "Timur (IT service desk)") @Size(max = 120) String itContact) {

  /** The Lab 4 shape: key and title only. */
  public CreateOnboardingRequest(String businessKey, String title) {
    this(businessKey, title, null, null, null, null, null, null);
  }

  public OnboardingPeople people() {
    return new OnboardingPeople(blankToNull(newHire), blankToNull(position), blankToNull(department),
        startDate, blankToNull(mentor), blankToNull(itContact));
  }

  private static String blankToNull(String s) {
    return s == null || s.isBlank() ? null : s.trim();
  }
}
