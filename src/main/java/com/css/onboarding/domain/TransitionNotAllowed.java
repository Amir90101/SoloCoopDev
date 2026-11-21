package com.css.onboarding.domain;

/** A move the status table forbids. Still an IllegalStateException, so Lab 1 tests hold. */
public class TransitionNotAllowed extends IllegalStateException {
  public TransitionNotAllowed(String message) {
    super(message);
  }
}
