package com.cryptoswap.exchange.infrastructure.stream;

import com.cryptoswap.exchange.domain.EventPublisher;
import com.cryptoswap.exchange.domain.exchange.model.events.ApprovalAnswered;
import com.cryptoswap.exchange.domain.exchange.model.events.DepositAddressReleaseRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.DepositPostingRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.DepositScreeningRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.ExchangeCreated;
import com.cryptoswap.exchange.domain.exchange.model.events.ExchangeStatusChanged;
import com.cryptoswap.exchange.domain.exchange.model.events.HoldingMoveRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.HoldingPostingRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.PayoutPostingRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.PayoutRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.RefundAddressGiven;
import com.cryptoswap.exchange.domain.exchange.model.events.RefundPostingRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.RefundRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.SweepPostingRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.SweepRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.VenueCreditRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.VenueOrderPostingRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.VenueOrderRequested;
import com.cryptoswap.exchange.domain.statemachine.StateChangedEvent;
import com.cryptoswap.exchange.domain.unassigneddeposit.model.events.UnassignedDepositPostingRequested;
import com.cryptoswap.exchange.domain.unassigneddeposit.model.events.UnassignedDepositReturnRequested;
import com.cryptoswap.exchange.infrastructure.stream.mapper.ExchangeEventMapper;
import com.cryptoswap.exchange.infrastructure.workflow.ApprovalSignalEntry;
import com.cryptoswap.exchange.infrastructure.workflow.ExchangeWorkflowStart;
import com.cryptoswap.exchange.infrastructure.workflow.RefundAddressSignalEntry;
import io.namastack.outbox.Outbox;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

// Writes the outbox entry for an event in the caller's transaction, so it is relayed only if the change commits.
// Every entry is keyed by the Exchange ID, so one Exchange's entries stay in order, and an unassigned deposit's by its
// Deposit Address, as it has no Exchange (ADR-0014, #44). A created Exchange
// asks for its Workflow to start (ADR-0024); a Status change is published on the Status topic as its contract; a
// requested Posting asks ledger-service to record the deposit, the sweep or a Venue Order, a requested screening asks
// compliance-service for it, a requested sweep asks custody-service to send it to the Venue, a requested Venue
// credit asks venue-service to report it, and a requested Venue Order asks venue-service to place it, each as the
// contract the acting service owns. A Refund Address the Guest gave asks for its Workflow to be signalled (#31). A
// Deposit Address whose cooldown ended asks custody-service to release it (#33). An unclaimed deposit's move to the
// holding wallet asks custody-service to send it, and its confirmed move asks ledger-service to record it (#34).
@Component
@RequiredArgsConstructor
class OutboxEventPublisher implements EventPublisher<StateChangedEvent> {

  private final Outbox outbox;
  private final ExchangeEventMapper mapper;

  @Override
  @Transactional(propagation = Propagation.MANDATORY)
  public void publish(@Nullable StateChangedEvent event) {
    switch (event) {
      case null -> {
        // a transition declared with noAction()
      }
      case ExchangeCreated created -> outbox.schedule(
        new ExchangeWorkflowStart(created.publicId(), created.depositDeadline()), created.publicId().toString());
      case ExchangeStatusChanged changed -> outbox.schedule(mapper.toEvent(changed),
        changed.publicId().toString());
      case DepositPostingRequested requested -> outbox.schedule(mapper.toPostingRequest(requested),
        requested.publicId().toString());
      case DepositScreeningRequested requested -> outbox.schedule(mapper.toScreeningRequest(requested),
        requested.publicId().toString());
      case SweepRequested requested -> outbox.schedule(mapper.toTransferRequest(requested),
        requested.publicId().toString());
      case VenueCreditRequested requested -> outbox.schedule(mapper.toWatchRequest(requested),
        requested.publicId().toString());
      case SweepPostingRequested requested -> outbox.schedule(mapper.toPostingRequest(requested),
        requested.publicId().toString());
      case VenueOrderRequested requested -> outbox.schedule(mapper.toPlaceOrderCommand(requested),
        requested.publicId().toString());
      case VenueOrderPostingRequested requested -> outbox.schedule(mapper.toPostingRequest(requested),
        requested.publicId().toString());
      case PayoutRequested requested -> outbox.schedule(mapper.toWithdrawCommand(requested),
        requested.publicId().toString());
      case PayoutPostingRequested requested -> outbox.schedule(mapper.toPostingRequest(requested),
        requested.publicId().toString());
      case RefundRequested requested -> outbox.schedule(mapper.toTransferRequest(requested),
        requested.publicId().toString());
      case RefundPostingRequested requested -> outbox.schedule(mapper.toPostingRequest(requested),
        requested.publicId().toString());
      case HoldingMoveRequested requested -> outbox.schedule(mapper.toTransferRequest(requested),
        requested.publicId().toString());
      case HoldingPostingRequested requested -> outbox.schedule(mapper.toPostingRequest(requested),
        requested.publicId().toString());
      case DepositAddressReleaseRequested requested -> outbox.schedule(mapper.toReleaseCommand(requested),
        requested.publicId().toString());
      case RefundAddressGiven given -> outbox.schedule(new RefundAddressSignalEntry(given.publicId()),
        given.publicId().toString());
      case ApprovalAnswered answered -> outbox.schedule(new ApprovalSignalEntry(answered.publicId()),
        answered.publicId().toString());
      case UnassignedDepositPostingRequested requested -> outbox.schedule(mapper.toPostingRequest(requested),
        requested.depositAddress());
      case UnassignedDepositReturnRequested requested -> outbox.schedule(mapper.toTransferRequest(requested),
        requested.depositAddress());
      default -> throw new IllegalArgumentException("No outbox entry for " + event.getClass().getSimpleName());
    }
  }
}
