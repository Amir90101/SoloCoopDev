package com.css.onboarding.domain;

/** The downstream did not answer in time, or answered 429 / 5xx. Worth trying later, never in a loop. */
public class DownstreamUnavailable extends RuntimeException {
  public DownstreamUnavailable(String message) {
    super(message);
  }
}
