package com.cryptoswap.exchange.domain.exchange.model.core;

import static lombok.AccessLevel.PACKAGE;

import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import com.cryptoswap.exchange.domain.estimate.model.core.Pair;
import com.cryptoswap.exchange.domain.estimate.model.core.Side;
import com.cryptoswap.exchange.domain.exceptions.ExchangeStateMachineException;
import com.cryptoswap.exchange.domain.exchange.model.ExchangeChangeResult;
import com.cryptoswap.exchange.domain.exchange.model.events.ExchangeCreated;
import com.cryptoswap.exchange.domain.statemachine.StateMachine;
import com.cryptoswap.exchange.domain.statemachine.StateProvider;
import com.github.f4b6a3.uuid.UuidCreator;
import lombok.Builder;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

// One Guest swap, from creation through deposit to payout. Its publicId is the Exchange ID, a random
// UUID so status pages cannot be guessed (ADR-0012); the internal id is time-ordered. The Stage is ours
// and maps to the Status a Guest sees; the Exchange Workflow drives it (ADR-0005, ADR-0024), and the
// table below lists every Stage change the record allows (ADR-0011).
@Builder(toBuilder = true, access = PACKAGE)
public record Exchange(
  UUID id,
  UUID publicId,
  @Nullable Long version,
  Channel channel,
  IdempotencyKey idempotencyKey,
  Pair pair,
  Side side,
  CryptoAmount sendAmount,
  CryptoAmount receiveAmount,
  String recipientAddress,
  @Nullable String refundAddress,
  @Nullable String email,
  ActionSecretHash actionSecretHash,
  String depositAddress,
  Instant depositDeadline,
  Instant createdAt,
  List<StageHistory> stageHistory) implements StateProvider<Exchange.Stage> {

  // Our position in the lifecycle. #18 and #29 add the Stages after Waiting, each with its Status.
  public enum Stage {

    AWAITING_DEPOSIT;

    // The Status a Guest sees; every Stage has exactly one (ADR-0011).
    public Status status() {
      return switch (this) {
        case AWAITING_DEPOSIT -> Status.WAITING;
      };
    }
  }

  // What a Guest sees of the Exchange's progress (CONTEXT.md, Status).
  public enum Status {

    WAITING(false), CONFIRMING(false), EXCHANGING(false), SENDING(false), FINISHED(true), AWAITING_APPROVAL(
      false), VERIFYING(false), FAILED(false), REFUND_PENDING(false), REFUNDED(true), EXPIRED(false);

    private final boolean finalState;

    Status(boolean finalState) {
      this.finalState = finalState;
    }

    // Whether the Exchange can change no more. Failed and Expired are not final: a refund or a late
    // deposit still moves them (#3).
    public boolean isFinalState() {
      return finalState;
    }
  }

  // No Stage change is listed yet: #18 adds the deposit, #29 the expiry.
  static final StateMachine<Stage, Exchange> STATE_MACHINE = StateMachine.<Stage, Exchange>builder()
    .withExceptionProvider(ExchangeStateMachineException::new)
    .build();

  public Exchange {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(publicId, "publicId");
    Objects.requireNonNull(channel, "channel");
    Objects.requireNonNull(idempotencyKey, "idempotencyKey");
    Objects.requireNonNull(pair, "pair");
    Objects.requireNonNull(side, "side");
    Objects.requireNonNull(sendAmount, "sendAmount");
    Objects.requireNonNull(receiveAmount, "receiveAmount");
    Objects.requireNonNull(recipientAddress, "recipientAddress");
    Objects.requireNonNull(actionSecretHash, "actionSecretHash");
    Objects.requireNonNull(depositAddress, "depositAddress");
    Objects.requireNonNull(depositDeadline, "depositDeadline");
    Objects.requireNonNull(createdAt, "createdAt");
    stageHistory = List.copyOf(Objects.requireNonNull(stageHistory, "stageHistory"));
    if (stageHistory.isEmpty()) {
      throw new IllegalArgumentException("An Exchange has at least one Stage");
    }
  }

  // An Exchange in Waiting, under the Exchange ID its creation bound to the idempotency key; its
  // deadline is the deposit window from now.
  public static ExchangeChangeResult createNew(NewExchange created, DepositWindow window, Clock clock) {
    var request = created.request();
    var estimate = created.estimate();
    var now = clock.instant().truncatedTo(ChronoUnit.MICROS);
    var exchange = Exchange.builder()
      .id(UuidCreator.getTimeOrderedEpoch())
      .publicId(created.exchangeId())
      .version(null)
      .channel(request.channel())
      .idempotencyKey(request.idempotencyKey())
      .pair(estimate.pair())
      .side(estimate.side())
      .sendAmount(estimate.send())
      .receiveAmount(estimate.receive())
      .recipientAddress(request.recipientAddress())
      .refundAddress(request.refundAddress())
      .email(request.email())
      .actionSecretHash(request.actionSecretHash())
      .depositAddress(created.depositAddress())
      .depositDeadline(now.plus(window.duration()))
      .createdAt(now)
      .stageHistory(List.of(StageHistory.newStage(Stage.AWAITING_DEPOSIT, now)))
      .build();
    return new ExchangeChangeResult(exchange, new ExchangeCreated(exchange.publicId(), exchange.depositDeadline()));
  }

  // A random Exchange ID, never time-based (ADR-0012).
  public static UUID newExchangeId() {
    return UuidCreator.getRandomBased();
  }

  public Status status() {
    return getCurrentState().status();
  }

  @Override
  public UUID getIdentifier() {
    return publicId;
  }

  @Override
  public Stage getCurrentState() {
    return stageHistory.getLast().stage();
  }
}
