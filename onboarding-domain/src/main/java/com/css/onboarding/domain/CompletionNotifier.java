package com.css.onboarding.domain;

/**
 * Outbound port: tell the IT access service that an onboarding is DONE.
 * The adapter lives in client (RestClient); unit tests mock this interface.
 * Throws {@link DownstreamUnavailable} or {@link DownstreamRejected}.
 */
public interface CompletionNotifier {
  void completed(String businessKey);
}
