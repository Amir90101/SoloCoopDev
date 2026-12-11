package com.css.onboarding.client;

import com.css.onboarding.domain.CompletionNotifier;
import com.css.onboarding.domain.DownstreamRejected;
import com.css.onboarding.domain.DownstreamUnavailable;
import com.css.onboarding.dto.OnboardingCompletedEvent;
import com.css.onboarding.handler.CorrelationId;
import org.slf4j.MDC;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

/**
 * The real adapter of the CompletionNotifier port: one POST to the IT access service.
 * RestClient (not WebClient), connect and read timeout = app.downstream.timeout. No retry here.
 */
@Component
public class HttpCompletionNotifier implements CompletionNotifier {

  static final String PATH = "/api/v1/onboarding-events";

  private final RestClient http;

  public HttpCompletionNotifier(DownstreamProperties downstream) {
    SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
    factory.setConnectTimeout(downstream.timeout());
    factory.setReadTimeout(downstream.timeout());
    this.http = RestClient.builder()
        .baseUrl(downstream.baseUrl().toString())
        .requestFactory(factory)
        .build();
  }

  @Override
  public void completed(String businessKey) {
    try {
      http.post()
          .uri(PATH)
          .contentType(MediaType.APPLICATION_JSON)
          .header(CorrelationId.HEADER, MDC.get(CorrelationId.MDC_KEY)) // the same id as the request
          .body(new OnboardingCompletedEvent(businessKey, "DONE"))
          .retrieve()
          .toBodilessEntity();
    } catch (RestClientResponseException ex) {
      throw fromStatus(ex.getStatusCode());
    } catch (ResourceAccessException ex) {
      // Connect timeout, read timeout, connection refused.
      throw new DownstreamUnavailable("downstream unavailable");
    } catch (RestClientException ex) {
      throw new DownstreamUnavailable("downstream unavailable");
    }
  }

  /** 429 and 5xx: they may recover later. Any other 4xx: they refused this request. */
  static RuntimeException fromStatus(HttpStatusCode status) {
    if (status.value() == 429 || status.is5xxServerError()) {
      return new DownstreamUnavailable("downstream unavailable (" + status.value() + ")");
    }
    return new DownstreamRejected("downstream rejected the request (" + status.value() + ")");
  }
}
