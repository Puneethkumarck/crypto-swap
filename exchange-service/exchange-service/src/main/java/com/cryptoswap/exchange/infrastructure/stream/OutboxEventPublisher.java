package com.cryptoswap.exchange.infrastructure.stream;

import com.cryptoswap.exchange.domain.EventPublisher;
import com.cryptoswap.exchange.domain.exchange.model.events.AddressScreeningRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.ApprovalAnswered;
import com.cryptoswap.exchange.domain.exchange.model.events.DepositAddressReleaseRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.DepositPostingRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.DepositScreeningRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.ExchangeCreated;
import com.cryptoswap.exchange.domain.exchange.model.events.ExchangeStatusChanged;
import com.cryptoswap.exchange.domain.exchange.model.events.ExtraDepositChanged;
import com.cryptoswap.exchange.domain.exchange.model.events.ExtraDepositPostingRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.ExtraDepositReturnRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.HoldingMoveRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.HoldingPostingRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.PayoutPostingRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.PayoutRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.RecoveryOrdered;
import com.cryptoswap.exchange.domain.exchange.model.events.RefundAddressGiven;
import com.cryptoswap.exchange.domain.exchange.model.events.RefundPostingRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.RefundRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.ReviewDecided;
import com.cryptoswap.exchange.domain.exchange.model.events.SellBackPostingRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.SweepPostingRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.SweepRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.VenueCreditRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.VenueOrderPostingRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.VenueOrderRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.VenueReturnPostingRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.VenueReturnRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.VenueReturnSurplusPostingRequested;
import com.cryptoswap.exchange.domain.statemachine.StateChangedEvent;
import com.cryptoswap.exchange.domain.unassigneddeposit.model.events.UnassignedDepositPostingRequested;
import com.cryptoswap.exchange.domain.unassigneddeposit.model.events.UnassignedDepositReturnRequested;
import com.cryptoswap.exchange.domain.writeoff.model.events.ShortfallWriteOffSettled;
import com.cryptoswap.exchange.domain.writeoff.model.events.WriteOffDue;
import com.cryptoswap.exchange.domain.writeoff.model.events.WriteOffPostingRequested;
import com.cryptoswap.exchange.infrastructure.stream.mapper.ExchangeEventMapper;
import com.cryptoswap.exchange.infrastructure.workflow.ApprovalSignalEntry;
import com.cryptoswap.exchange.infrastructure.workflow.ExchangeWorkflowStart;
import com.cryptoswap.exchange.infrastructure.workflow.ExtraDepositSignalEntry;
import com.cryptoswap.exchange.infrastructure.workflow.RecoverySignalEntry;
import com.cryptoswap.exchange.infrastructure.workflow.RefundAddressSignalEntry;
import com.cryptoswap.exchange.infrastructure.workflow.ReviewSignalEntry;
import com.cryptoswap.exchange.infrastructure.workflow.ShortfallSignalEntry;
import io.namastack.outbox.Outbox;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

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
      }
      case ExchangeCreated created -> outbox.schedule(
        new ExchangeWorkflowStart(created.publicId(), created.depositDeadline()), created.publicId().toString());
      case ExchangeStatusChanged changed -> outbox.schedule(mapper.toEvent(changed),
        changed.publicId().toString());
      case DepositPostingRequested requested -> outbox.schedule(mapper.toPostingRequest(requested),
        requested.publicId().toString());
      case DepositScreeningRequested requested -> outbox.schedule(mapper.toScreeningRequest(requested),
        requested.publicId().toString());
      case AddressScreeningRequested requested -> outbox.schedule(mapper.toAddressScreeningRequest(requested),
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
      case ReviewDecided decided -> outbox.schedule(new ReviewSignalEntry(decided.publicId()),
        decided.publicId().toString());
      case RecoveryOrdered ordered -> outbox.schedule(new RecoverySignalEntry(ordered.publicId()),
        ordered.publicId().toString());
      case VenueReturnRequested requested -> outbox.schedule(mapper.toWithdrawCommand(requested),
        requested.publicId().toString());
      case VenueReturnPostingRequested requested -> outbox.schedule(mapper.toPostingRequest(requested),
        requested.publicId().toString());
      case SellBackPostingRequested requested -> outbox.schedule(mapper.toPostingRequest(requested),
        requested.publicId().toString());
      case VenueReturnSurplusPostingRequested requested -> outbox.schedule(mapper.toPostingRequest(requested),
        requested.publicId().toString());
      case UnassignedDepositPostingRequested requested -> outbox.schedule(mapper.toPostingRequest(requested),
        requested.depositAddress());
      case UnassignedDepositReturnRequested requested -> outbox.schedule(mapper.toTransferRequest(requested),
        requested.depositAddress());
      case ExtraDepositChanged changed -> outbox.schedule(new ExtraDepositSignalEntry(changed.publicId(),
        changed.transferId()), changed.publicId().toString());
      case ExtraDepositPostingRequested requested -> outbox.schedule(mapper.toPostingRequest(requested),
        requested.publicId().toString());
      case ExtraDepositReturnRequested requested -> outbox.schedule(mapper.toTransferRequest(requested),
        requested.publicId().toString());
      case WriteOffPostingRequested requested -> outbox.schedule(mapper.toPostingRequest(requested), requested.key());
      case WriteOffDue due -> outbox.schedule(WriteOffDueEntry.of(due.writeOff()), due.key());
      case ShortfallWriteOffSettled settled -> outbox.schedule(new ShortfallSignalEntry(settled.exchangeId(),
        settled.origin(), settled.posted()), settled.exchangeId().toString());
      default -> throw new IllegalArgumentException("No outbox entry for " + event.getClass().getSimpleName());
    }
  }
}
