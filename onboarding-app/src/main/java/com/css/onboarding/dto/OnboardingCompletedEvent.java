package com.css.onboarding.dto;

/**
 * Body of the outbound POST to the IT access service.
 * Business key and status only: no title, no names, no IIN, no token.
 */
public record OnboardingCompletedEvent(String businessKey, String status) {
}
