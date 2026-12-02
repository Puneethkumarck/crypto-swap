package com.cryptoswap.exchange.domain.creationpause;

import com.cryptoswap.exchange.domain.common.model.UserDetails;
import com.cryptoswap.exchange.domain.creationpause.model.core.CreationPause;
import com.cryptoswap.exchange.domain.creationpause.model.core.CreationScope;
import com.cryptoswap.exchange.domain.operatoraction.OperatorActionRepository;
import com.cryptoswap.exchange.domain.operatoraction.model.core.OperatorAction;
import com.cryptoswap.exchange.domain.operatoraction.model.core.OperatorActionType;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import java.time.Clock;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

// Pauses and resumes the creation of new Exchanges for a scope (#3, story 81). A change and the
// operator action that records it commit together, so neither exists without the other; the action
// is append-only and takes no lock. A scope already in the asked-for state is left alone, and nothing
// is recorded. Log lines name the scope, never the operator.
@Slf4j
@Service
@RequiredArgsConstructor
public class CreationPauseCommandHandler {

  private final CreationPauseRepository pauses;
  private final OperatorActionRepository actions;
  private final Clock clock;

  @Transactional
  public void pause(CreationScope scope, UserDetails operator, String reason) {
    var existing = pauses.findByScope(scope);
    if (existing.isPresent() && existing.get().isPaused()) {
      log.info("Creation already paused scope={}", scope.reference());
      return;
    }
    var change = existing.isPresent()
      ? existing.get().pause(operator, reason, clock)
      : CreationPause.createNew(scope, operator, reason, clock);
    pauses.save(change.creationPause());
    actions.save(OperatorAction.record(operator, OperatorActionType.PAUSE_CREATION, scope.subject(), reason, clock));
    log.info("Creation paused scope={}", scope.reference());
  }

  @Transactional
  public void resume(CreationScope scope, UserDetails operator, String reason) {
    var existing = pauses.findByScope(scope).filter(CreationPause::isPaused);
    if (existing.isEmpty()) {
      log.info("Creation not paused, nothing to resume scope={}", scope.reference());
      return;
    }
    pauses.save(existing.get().resume(operator, reason, clock).creationPause());
    actions.save(OperatorAction.record(operator, OperatorActionType.RESUME_CREATION, scope.subject(), reason, clock));
    log.info("Creation resumed scope={}", scope.reference());
  }
}
