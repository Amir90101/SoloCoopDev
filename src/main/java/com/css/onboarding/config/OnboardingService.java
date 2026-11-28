package com.css.onboarding.config;

import static com.css.onboarding.persistence.OnboardingMapper.toDomain;
import static com.css.onboarding.persistence.OnboardingMapper.toEntity;

import com.css.onboarding.domain.CompletionNotifier;
import com.css.onboarding.domain.DuplicateOnboarding;
import com.css.onboarding.domain.Onboarding;
import com.css.onboarding.domain.OnboardingId;
import com.css.onboarding.domain.OnboardingNotFound;
import com.css.onboarding.domain.OnboardingStatus;
import com.css.onboarding.domain.Rule;
import com.css.onboarding.persistence.OnboardingEntity;
import com.css.onboarding.persistence.OnboardingJpa;
import com.css.onboarding.persistence.OnboardingMapper;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OnboardingService {

  private static final System.Logger LOG = System.getLogger("onboarding");

  private final Rule rules;
  private final OnboardingJpa onboardings;
  private final CompletionNotifier notifier;

  public OnboardingService(Rule rules, OnboardingJpa onboardings, CompletionNotifier notifier) {
    this.rules = rules;
    this.onboardings = onboardings;
    this.notifier = notifier;
  }

  public OnboardingStatus move(String businessKey, OnboardingStatus from, OnboardingStatus to) {
    rules.check(from, to);
    if (to instanceof OnboardingStatus.Done) {
      notifier.completed(businessKey);
    }
    return to;
  }

  /** One transaction per call. Returns the domain view, never the entity. */
  @Transactional
  public Onboarding register(OnboardingId id, String businessKey, String title) {
    requireKey(businessKey);
    OnboardingEntity row = toEntity(id.value(), businessKey, new OnboardingStatus.Planned(), title);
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

  /** Started -> Done. The locked action: HR only, same role as the URL rule. */
  @PreAuthorize("hasRole('HR')")
  @Transactional
  public Onboarding complete(OnboardingId id, String actor) {
    return change(id, new OnboardingStatus.Done(), actor);
  }

  /** The policy decides; a forbidden move throws before the row is touched. */
  private Onboarding change(OnboardingId id, OnboardingStatus to, String actor) {
    OnboardingEntity row = onboardings.findById(id.value()).orElseThrow(() -> new OnboardingNotFound(id));
    OnboardingStatus from = OnboardingMapper.toStatus(row.getStatus());
    move(row.getBusinessKey(), from, to);
    row.setStatus(OnboardingMapper.toColumn(to));
    LOG.log(System.Logger.Level.INFO, "onboarding {0} {1} -> {2} by {3}",
        row.getBusinessKey(), from.code(), to.code(), actor);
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
