package com.css.onboarding.dto;

import com.css.onboarding.domain.Onboarding;
import com.css.onboarding.domain.OnboardingPeople;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;
import java.util.UUID;

/** What goes on the wire. The JPA entity never does. Empty people fields are null. */
public record OnboardingResponse(
    UUID id,
    @Schema(example = "OB-7") String businessKey,
    @Schema(example = "PLANNED", allowableValues = {"PLANNED", "STARTED", "DONE"}) String status,
    @Schema(example = "Backend developer onboarding") String title,
    @Schema(example = "Alex Kim") String newHire,
    @Schema(example = "Backend developer") String position,
    @Schema(example = "Engineering") String department,
    @Schema(example = "2026-12-14", type = "string", format = "date") LocalDate startDate,
    @Schema(example = "Dana Lee") String mentor,
    @Schema(example = "Timur (IT service desk)") String itContact) {

  public static OnboardingResponse from(Onboarding onboarding) {
    OnboardingPeople p = onboarding.people();
    return new OnboardingResponse(
        onboarding.id().value(),
        onboarding.businessKey(),
        onboarding.status().code(),
        onboarding.title(),
        p.newHire(), p.position(), p.department(), p.startDate(), p.mentor(), p.itContact());
  }
}
