package com.css.onboarding.domain;

/** The downstream answered 4xx (not 429): it refused this request. Sending it again will not help. */
public class DownstreamRejected extends RuntimeException {
  public DownstreamRejected(String message) {
    super(message);
  }
}
