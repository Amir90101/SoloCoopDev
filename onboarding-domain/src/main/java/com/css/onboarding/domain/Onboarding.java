package com.css.onboarding.domain;

/** What the service hands out. Not the entity, not the JSON. */
public record Onboarding(
    OnboardingId id, String businessKey, OnboardingStatus status, String title, OnboardingPeople people) {

  public Onboarding {
    people = people == null ? OnboardingPeople.none() : people;
  }

  /** An onboarding without people filled in (as created before V2). */
  public Onboarding(OnboardingId id, String businessKey, OnboardingStatus status, String title) {
    this(id, businessKey, status, title, OnboardingPeople.none());
  }
}
