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
