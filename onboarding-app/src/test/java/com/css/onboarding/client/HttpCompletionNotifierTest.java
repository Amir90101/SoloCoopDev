package com.css.onboarding.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.css.onboarding.domain.DownstreamRejected;
import com.css.onboarding.domain.DownstreamUnavailable;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;

/**
 * The real socket test. A JDK HttpServer on 127.0.0.1, no Spring context.
 * Each server counts the requests it got, so "one POST, no retry" is checked too.
 */
class HttpCompletionNotifierTest {

  private HttpServer server;
  private final AtomicInteger calls = new AtomicInteger();
  private final AtomicReference<String> body = new AtomicReference<>();
  private final AtomicReference<String> correlation = new AtomicReference<>();

  /** Starts a server that waits {@code sleepMs}, then answers {@code status}. */
  private HttpCompletionNotifier client(int status, long sleepMs, Duration timeout) throws IOException {
    server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    server.createContext(HttpCompletionNotifier.PATH, (HttpExchange ex) -> {
      calls.incrementAndGet();
      body.set(new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
      correlation.set(ex.getRequestHeaders().getFirst("X-Correlation-Id"));
      try {
        Thread.sleep(sleepMs);
      } catch (InterruptedException e) {
        Thread.currentThread().interrupt();
      }
      ex.sendResponseHeaders(status, -1);
      ex.close();
    });
    server.start();
    URI base = URI.create("http://127.0.0.1:" + server.getAddress().getPort());
    return new HttpCompletionNotifier(new DownstreamProperties(base, timeout));
  }

  @AfterEach
  void stop() {
    MDC.clear();
    if (server != null) {
      server.stop(0);
    }
  }

  @Test
  void slowServerHitsTheReadTimeout() throws IOException {
    HttpCompletionNotifier notifier = client(200, 1000, Duration.ofMillis(200));
    long started = System.nanoTime();
    assertThrows(DownstreamUnavailable.class, () -> notifier.completed("OB-7"));
    long tookMs = Duration.ofNanos(System.nanoTime() - started).toMillis();
    assertTrue(tookMs < 900, "gave up after the 200ms timeout, not after the 1s sleep: " + tookMs);
    assertEquals(1, calls.get(), "one POST, no retry");
  }

  @Test
  void fast503IsUnavailableAndCalledOnce() throws IOException {
    HttpCompletionNotifier notifier = client(503, 0, Duration.ofMillis(200));
    assertThrows(DownstreamUnavailable.class, () -> notifier.completed("OB-7"));
    assertEquals(1, calls.get());
  }

  @Test
  void tooManyRequestsIsUnavailable() throws IOException {
    HttpCompletionNotifier notifier = client(429, 0, Duration.ofMillis(200));
    assertThrows(DownstreamUnavailable.class, () -> notifier.completed("OB-7"));
  }

  @Test
  void their400IsRejected() throws IOException {
    HttpCompletionNotifier notifier = client(400, 0, Duration.ofMillis(200));
    assertThrows(DownstreamRejected.class, () -> notifier.completed("OB-7"));
    assertEquals(1, calls.get());
  }

  @Test
  void okSendsTheSameCorrelationIdAndNoTitle() throws IOException {
    HttpCompletionNotifier notifier = client(204, 0, Duration.ofMillis(500));
    MDC.put("correlationId", "ob-test-1");
    notifier.completed("OB-7");
    assertEquals(1, calls.get());
    assertEquals("ob-test-1", correlation.get());
    assertTrue(body.get().contains("\"businessKey\":\"OB-7\""));
    assertTrue(body.get().contains("\"status\":\"DONE\""));
    assertFalse(body.get().contains("title"));
  }

  @Test
  void nobodyListeningIsUnavailable() {
    HttpCompletionNotifier notifier = new HttpCompletionNotifier(
        new DownstreamProperties(URI.create("http://127.0.0.1:1"), Duration.ofMillis(200)));
    assertThrows(DownstreamUnavailable.class, () -> notifier.completed("OB-7"));
  }
}
