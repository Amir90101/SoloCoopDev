package com.css.onboarding.domain;

import java.time.LocalDate;

/**
 * The people around one onboarding. They do not log in: only MANAGER and HR do.
 * The manager prepares the plan, HR the documents and sign-off, IT the accounts and laptop,
 * the mentor the first weeks. Every field may be empty (rows from before V2).
 */
public record OnboardingPeople(
    String newHire, String position, String department, LocalDate startDate, String mentor, String itContact) {

  public static OnboardingPeople none() {
    return new OnboardingPeople(null, null, null, null, null, null);
  }
}
