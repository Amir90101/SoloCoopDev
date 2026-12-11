package com.css.onboarding.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.css.onboarding.domain.CompletionNotifier;
import com.css.onboarding.domain.DownstreamRejected;
import com.css.onboarding.domain.DownstreamUnavailable;
import com.css.onboarding.domain.Onboarding;
import com.css.onboarding.domain.OnboardingId;
import com.css.onboarding.domain.OnboardingPolicy;
import com.css.onboarding.domain.OnboardingStatus;
import com.css.onboarding.persistence.OnboardingEntity;
import com.css.onboarding.persistence.OnboardingJpa;
import com.css.onboarding.persistence.OnboardingMapper;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;

/** Outbound port is mocked. No HTTP, no database, no Spring context. */
class OnboardingServiceTest {

  private final CompletionNotifier notifier = mock(CompletionNotifier.class);
  private final OnboardingJpa jpa = mock(OnboardingJpa.class);
  private final PlatformTransactionManager transactions = mock(PlatformTransactionManager.class);
  private final OnboardingService service =
      new OnboardingService(OnboardingPolicy.defaultRule(), jpa, notifier, transactions);

  private OnboardingId rowIn(OnboardingStatus status) {
    when(transactions.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
    OnboardingId id = OnboardingId.newId();
    OnboardingEntity row = OnboardingMapper.toEntity(id.value(), "OB-7", status, "New hire Alex");
    when(jpa.findById(id.value())).thenReturn(Optional.of(row));
    return id;
  }

  @Test
  void completeCommitsThenNotifiesOnce() {
    OnboardingId id = rowIn(new OnboardingStatus.Started());
    Onboarding done = service.complete(id, "nurlan");
    assertEquals(new OnboardingStatus.Done(), done.status());
    verify(transactions).commit(any());
    verify(notifier, times(1)).completed("OB-7");
  }

  /** Side effect after commit: a timeout keeps DONE, the caller still succeeds, no second call. */
  @Test
  void downstreamTimeoutKeepsDoneAndIsNotRetried() {
    OnboardingId id = rowIn(new OnboardingStatus.Started());
    doThrow(new DownstreamUnavailable("downstream unavailable")).when(notifier).completed("OB-7");
    Onboarding done = service.complete(id, "nurlan");
    assertEquals(new OnboardingStatus.Done(), done.status());
    verify(notifier, times(1)).completed("OB-7");
  }

  @Test
  void downstreamRejectionAlsoKeepsDone() {
    OnboardingId id = rowIn(new OnboardingStatus.Started());
    doThrow(new DownstreamRejected("downstream rejected the request")).when(notifier).completed("OB-7");
    assertEquals(new OnboardingStatus.Done(), service.complete(id, "nurlan").status());
    verify(notifier, times(1)).completed("OB-7");
  }

  @Test
  void forbiddenMoveRollsBackAndDoesNotNotify() {
    OnboardingId id = rowIn(new OnboardingStatus.Planned());
    assertThrows(IllegalStateException.class, () -> service.complete(id, "nurlan"));
    verify(transactions).rollback(any());
    verify(notifier, never()).completed(any());
  }
}
