package com.cryptoswap.exchange.domain.creationpause.model.core;

import static lombok.AccessLevel.PACKAGE;

import com.cryptoswap.exchange.domain.common.model.UserDetails;
import com.cryptoswap.exchange.domain.creationpause.model.CreationPauseChangeResult;
import com.cryptoswap.exchange.domain.exceptions.CreationPauseStateMachineException;
import com.cryptoswap.exchange.domain.statemachine.StateMachine;
import com.cryptoswap.exchange.domain.statemachine.StateProvider;
import com.github.f4b6a3.uuid.UuidCreator;
import lombok.Builder;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

// An operator's pause of the creation of new Exchanges for one scope, all pairs or one pair (#3,
// story 81). One record per scope, born paused; operators then resume and pause it again. Its history
// keeps who changed it, when and why. Nothing outside exchange-service follows it, so no change
// publishes an event.
@Builder(toBuilder = true, access = PACKAGE)
public record CreationPause(
  UUID id,
  UUID publicId,
  @Nullable Long version,
  CreationScope scope,
  List<StatusHistory> statusHistory) implements StateProvider<CreationPause.Status> {

  public enum Status {
    PAUSED, RESUMED
  }

  // @formatter:off
  static final StateMachine<Status, CreationPause> STATE_MACHINE = StateMachine.<Status, CreationPause>builder()
    .withExceptionProvider(CreationPauseStateMachineException::new)
    .withTransition(Status.PAUSED, Status.RESUMED, StateMachine.noAction())
    .withTransition(Status.RESUMED, Status.PAUSED, StateMachine.noAction())
    .build();
  // @formatter:on

  public CreationPause {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(publicId, "publicId");
    Objects.requireNonNull(scope, "scope");
    statusHistory = List.copyOf(Objects.requireNonNull(statusHistory, "statusHistory"));
    if (statusHistory.isEmpty()) {
      throw new IllegalArgumentException("A creation pause has at least one status");
    }
  }

  // The first pause of a scope.
  public static CreationPauseChangeResult createNew(CreationScope scope, UserDetails pausedBy, String reason,
    Clock clock) {
    var pause = CreationPause.builder()
      .id(UuidCreator.getTimeOrderedEpoch())
      .publicId(UuidCreator.getTimeOrderedEpoch())
      .version(null)
      .scope(scope)
      .statusHistory(List.of(StatusHistory.newStatus(Status.PAUSED, pausedBy, reason, clock)))
      .build();
    return new CreationPauseChangeResult(pause, null);
  }

  public CreationPauseChangeResult pause(UserDetails pausedBy, String reason, Clock clock) {
    return changeState(Status.PAUSED, pausedBy, reason, clock);
  }

  public CreationPauseChangeResult resume(UserDetails resumedBy, String reason, Clock clock) {
    return changeState(Status.RESUMED, resumedBy, reason, clock);
  }

  public boolean isPaused() {
    return getCurrentState() == Status.PAUSED;
  }

  // The entry that put the scope in its current status: while paused, who paused it, when and why.
  public StatusHistory lastChange() {
    return statusHistory.getLast();
  }

  @Override
  public UUID getIdentifier() {
    return publicId;
  }

  @Override
  public Status getCurrentState() {
    return statusHistory.getLast().status();
  }

  private CreationPauseChangeResult changeState(Status next, UserDetails by, String reason, Clock clock) {
    var action = STATE_MACHINE.getTransitionAction(this, next);
    var history = new ArrayList<>(statusHistory);
    history.add(StatusHistory.newStatus(next, by, reason, clock));
    var changed = toBuilder().statusHistory(List.copyOf(history)).build();
    return new CreationPauseChangeResult(changed, action.apply(changed));
  }
}
