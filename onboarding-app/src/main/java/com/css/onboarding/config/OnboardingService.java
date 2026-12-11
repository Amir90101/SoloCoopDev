package com.css.onboarding.config;

import static com.css.onboarding.persistence.OnboardingMapper.toDomain;
import static com.css.onboarding.persistence.OnboardingMapper.toEntity;

import com.css.onboarding.domain.CompletionNotifier;
import com.css.onboarding.domain.DownstreamRejected;
import com.css.onboarding.domain.DownstreamUnavailable;
import com.css.onboarding.domain.DuplicateOnboarding;
import com.css.onboarding.domain.Onboarding;
import com.css.onboarding.domain.OnboardingId;
import com.css.onboarding.domain.OnboardingNotFound;
import com.css.onboarding.domain.OnboardingPeople;
import com.css.onboarding.domain.OnboardingStatus;
import com.css.onboarding.domain.Rule;
import com.css.onboarding.persistence.OnboardingEntity;
import com.css.onboarding.persistence.OnboardingJpa;
import com.css.onboarding.persistence.OnboardingMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class OnboardingService {

  private static final Logger LOG = LoggerFactory.getLogger(OnboardingService.class);

  private final Rule rules;
  private final OnboardingJpa onboardings;
  private final CompletionNotifier notifier;
  private final TransactionTemplate tx;

  public OnboardingService(Rule rules, OnboardingJpa onboardings, CompletionNotifier notifier,
      PlatformTransactionManager transactions) {
    this.rules = rules;
    this.onboardings = onboardings;
    this.notifier = notifier;
    this.tx = new TransactionTemplate(transactions);
  }

  /** The rule chain decides. A forbidden move throws IllegalStateException (TransitionNotAllowed). */
  public OnboardingStatus move(OnboardingStatus from, OnboardingStatus to) {
    rules.check(from, to);
    return to;
  }

  /** Register without people (the Lab 3 call, still used by tests). */
  @Transactional
  public Onboarding register(OnboardingId id, String businessKey, String title) {
    return register(id, businessKey, title, OnboardingPeople.none());
  }

  /** One transaction per call. Returns the domain view, never the entity. */
  @Transactional
  public Onboarding register(OnboardingId id, String businessKey, String title, OnboardingPeople people) {
    requireKey(businessKey);
    OnboardingEntity row = toEntity(id.value(), businessKey, new OnboardingStatus.Planned(), title,
        people == null ? OnboardingPeople.none() : people);
    try {
      onboardings.insert(row);
      onboardings.flush();
    } catch (DataIntegrityViolationException ex) {
      throw new DuplicateOnboarding(businessKey);
    }
    return toDomain(row);
  }

  /** Reads only: no register, no move, no flush. */
  @Transactional(readOnly = true)
  public Onboarding get(OnboardingId id) {
    return onboardings.findById(id.value())
        .map(OnboardingMapper::toDomain)
        .orElseThrow(() -> new OnboardingNotFound(id));
  }

  /** Planned -> Started. Any signed-in role: the new hire's first day came. */
  @Transactional
  public Onboarding start(OnboardingId id, String actor) {
    return change(id, new OnboardingStatus.Started(), actor);
  }

  /**
   * Started -> Done. The locked action: HR only, same role as the URL rule.
   * Step 1 commits DONE. Step 2 is the side effect: one POST to the IT access service.
   * If step 2 times out, the row stays DONE, the caller still gets 200, the failure is logged
   * with the correlation id, and nobody calls again for this transition.
   */
  @PreAuthorize("hasRole('HR')")
  public Onboarding complete(OnboardingId id, String actor) {
    Onboarding done = tx.execute(status -> change(id, new OnboardingStatus.Done(), actor)); // committed here
    try {
      notifier.completed(done.businessKey());
    } catch (DownstreamUnavailable | DownstreamRejected ex) {
      LOG.warn("downstream side effect failed for onboarding {}: {}; status stays DONE, not retried",
          done.businessKey(), ex.getMessage());
    }
    return done;
  }

  /** The policy decides; a forbidden move throws before the row is touched. */
  private Onboarding change(OnboardingId id, OnboardingStatus to, String actor) {
    OnboardingEntity row = onboardings.findById(id.value()).orElseThrow(() -> new OnboardingNotFound(id));
    OnboardingStatus from = OnboardingMapper.toStatus(row.getStatus());
    move(from, to);
    row.setStatus(OnboardingMapper.toColumn(to));
    LOG.info("onboarding {} {} -> {} by {}", row.getBusinessKey(), from.code(), to.code(), actor);
    return toDomain(row);
  }

  /** One transaction, two inserts. The second one fails and takes the first with it. */
  @Transactional
  public void insertTwice(String businessKey) {
    requireKey(businessKey);
    onboardings.insert(newRow(businessKey, "first"));
    try {
      onboardings.insert(newRow(businessKey, "second")); // a second UUID, the same key
      onboardings.flush();
    } catch (DataIntegrityViolationException ex) {
      throw new DuplicateOnboarding(businessKey);
    }
  }

  private static OnboardingEntity newRow(String businessKey, String title) {
    return toEntity(OnboardingId.newId().value(), businessKey, new OnboardingStatus.Planned(), title);
  }

  private static void requireKey(String businessKey) {
    if (businessKey == null || businessKey.isBlank()) {
      throw new IllegalArgumentException("business key must not be blank");
    }
  }
}
