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
// is recorded. Log lines name the pause by its public id and scope, never the operator; a scope never
// paused has no pause, so its line names the scope alone.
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
      log.info("Creation already paused publicId={} scope={}", existing.get().publicId(), scope.reference());
      return;
    }
    var change = existing.isPresent()
      ? existing.get().pause(operator, reason, clock)
      : CreationPause.createNew(scope, operator, reason, clock);
    var pause = change.creationPause();
    pauses.save(pause);
    actions.save(OperatorAction.record(operator, OperatorActionType.PAUSE_CREATION, scope.subject(), reason, clock));
    log.info("Creation paused publicId={} scope={}", pause.publicId(), scope.reference());
  }

  @Transactional
  public void resume(CreationScope scope, UserDetails operator, String reason) {
    var existing = pauses.findByScope(scope);
    if (existing.isEmpty()) {
      log.info("Creation never paused, nothing to resume scope={}", scope.reference());
      return;
    }
    if (!existing.get().isPaused()) {
      log.info("Creation not paused, nothing to resume publicId={} scope={}", existing.get().publicId(),
        scope.reference());
      return;
    }
    var resumed = existing.get().resume(operator, reason, clock).creationPause();
    pauses.save(resumed);
    actions.save(OperatorAction.record(operator, OperatorActionType.RESUME_CREATION, scope.subject(), reason, clock));
    log.info("Creation resumed publicId={} scope={}", resumed.publicId(), scope.reference());
  }
}
