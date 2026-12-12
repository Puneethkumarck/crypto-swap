package com.cryptoswap.exchange.infrastructure.stream.mapper;

import com.cryptoswap.compliance.api.model.AddressScreeningRequest;
import com.cryptoswap.compliance.api.model.DepositScreeningRequest;
import com.cryptoswap.custody.api.model.AssetCode;
import com.cryptoswap.custody.api.model.ReleaseDepositAddressCommand;
import com.cryptoswap.custody.api.model.RequestTransferCommand;
import com.cryptoswap.custody.api.model.TransferPurpose;
import com.cryptoswap.exchange.api.model.ExchangeStatusChangedEvent;
import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import com.cryptoswap.exchange.domain.exchange.model.events.AddressScreeningRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.DepositAddressReleaseRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.DepositPostingRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.DepositScreeningRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.ExchangeStatusChanged;
import com.cryptoswap.exchange.domain.exchange.model.events.ExtraDepositPostingRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.ExtraDepositReturnRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.HoldingMoveRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.HoldingPostingRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.PayoutPostingRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.PayoutRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.RefundPostingRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.RefundRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.SellBackPostingRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.SweepPostingRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.SweepRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.VenueCreditRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.VenueOrderPostingRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.VenueOrderRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.VenueReturnPostingRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.VenueReturnRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.VenueReturnSurplusPostingRequested;
import com.cryptoswap.exchange.domain.unassigneddeposit.model.events.UnassignedDepositPostingRequested;
import com.cryptoswap.exchange.domain.unassigneddeposit.model.events.UnassignedDepositReturnRequested;
import com.cryptoswap.exchange.domain.writeoff.model.events.WriteOffPostingRequested;
import com.cryptoswap.ledger.api.model.Account;
import com.cryptoswap.ledger.api.model.PostingEntry;
import com.cryptoswap.ledger.api.model.PostingRequestedEvent;
import com.cryptoswap.ledger.api.model.Side;
import com.cryptoswap.venue.api.model.PlaceVenueOrderCommand;
import com.cryptoswap.venue.api.model.WatchDepositCommand;
import com.cryptoswap.venue.api.model.WithdrawCommand;
import java.util.ArrayList;
import java.util.List;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.ValueMapping;

@Mapper
public interface ExchangeEventMapper {

  String DEPOSIT_RECEIVED = "Deposit received";
  String SWEEP_TO_VENUE = "Sweep to the Venue";
  String VENUE_ORDER = "Venue Order %d";
  String PAYOUT = "Payout to the Guest";
  String VENUE_RETURN = "Return from the Venue to the Guest";
  String SELL_BACK = "Sell-back %d of a converted deposit";
  String VENUE_RETURN_SURPLUS = "Surplus of a converted deposit's sell-back";
  String REFUND = "Refund to the Guest";
  String HOLDING_MOVE = "Move to the holding wallet";

  @Mapping(target = "exchangeId", source = "publicId")
  ExchangeStatusChangedEvent toEvent(ExchangeStatusChanged event);

  @Mapping(target = "exchangeId", source = "publicId")
  @Mapping(target = "asset", source = "amount.asset")
  @Mapping(target = "amount", source = "amount.value")
  DepositScreeningRequest toScreeningRequest(DepositScreeningRequested event);

  @Mapping(target = "exchangeId", source = "publicId")
  AddressScreeningRequest toAddressScreeningRequest(AddressScreeningRequested event);

  com.cryptoswap.compliance.api.model.Asset toComplianceAsset(Asset asset);

  com.cryptoswap.ledger.api.model.Asset toLedgerAsset(Asset asset);

  default PostingRequestedEvent toPostingRequest(DepositPostingRequested event) {
    return PostingRequestedEvent.builder()
      .exchangeId(event.publicId())
      .reference(event.reference())
      .description(DEPOSIT_RECEIVED)
      .entries(List.of(entry(Account.CUSTODY, Side.DEBIT, event.amount()),
        entry(Account.OWED_TO_GUESTS, Side.CREDIT, event.amount())))
      .build();
  }

  default PostingRequestedEvent toPostingRequest(SweepPostingRequested event) {
    var entries = new ArrayList<PostingEntry>();
    entries.add(entry(Account.VENUE, Side.DEBIT, event.amount()));
    entries.add(entry(Account.CUSTODY, Side.CREDIT, event.amount()));
    var fee = event.networkFee();
    if (fee != null && fee.value().signum() > 0) {
      entries.add(entry(Account.NETWORK_FEES, Side.DEBIT, fee));
      entries.add(entry(Account.CUSTODY, Side.CREDIT, fee));
    }
    return PostingRequestedEvent.builder()
      .exchangeId(event.publicId())
      .reference(event.reference())
      .description(SWEEP_TO_VENUE)
      .entries(List.copyOf(entries))
      .build();
  }

  default PostingRequestedEvent toPostingRequest(VenueOrderPostingRequested event) {
    var entries = new ArrayList<PostingEntry>();
    addPair(entries, Account.OWED_TO_GUESTS, Account.VENUE, event.sold());
    addPair(entries, Account.VENUE, Account.OWED_TO_GUESTS, event.proceeds());
    addPair(entries, Account.VENUE_FEES, Account.VENUE, event.venueFee());
    addPair(entries, Account.OWED_TO_GUESTS, Account.MARGIN, event.leftover());
    return PostingRequestedEvent.builder()
      .exchangeId(event.publicId())
      .reference(event.reference())
      .description(VENUE_ORDER.formatted(event.number()))
      .entries(List.copyOf(entries))
      .build();
  }

  default PostingRequestedEvent toPostingRequest(SellBackPostingRequested event) {
    var entries = new ArrayList<PostingEntry>();
    addPair(entries, Account.OWED_TO_GUESTS, Account.VENUE, event.sold());
    addPair(entries, Account.VENUE, Account.OWED_TO_GUESTS, event.proceeds());
    addPair(entries, Account.VENUE_FEES, Account.VENUE, event.venueFee());
    addPair(entries, Account.OWED_TO_GUESTS, Account.MARGIN, event.leftover());
    addPair(entries, Account.OWED_TO_GUESTS, Account.VENUE_FEES, event.withheldVenueFees());
    return PostingRequestedEvent.builder()
      .exchangeId(event.publicId())
      .reference(event.reference())
      .description(SELL_BACK.formatted(event.number()))
      .entries(List.copyOf(entries))
      .build();
  }

  default PostingRequestedEvent toPostingRequest(VenueReturnSurplusPostingRequested event) {
    var entries = new ArrayList<PostingEntry>();
    addPair(entries, Account.OWED_TO_GUESTS, Account.MARGIN, event.surplus());
    return PostingRequestedEvent.builder()
      .exchangeId(event.publicId())
      .reference(event.reference())
      .description(VENUE_RETURN_SURPLUS)
      .entries(List.copyOf(entries))
      .build();
  }

  default PostingRequestedEvent toPostingRequest(PayoutPostingRequested event) {
    var entries = new ArrayList<PostingEntry>();
    addPair(entries, Account.OWED_TO_GUESTS, Account.VENUE, event.paidOut());
    addPair(entries, Account.NETWORK_FEES, Account.VENUE, event.networkFee());
    addPair(entries, Account.OWED_TO_GUESTS, Account.NETWORK_FEES, event.networkFee());
    addPair(entries, Account.OWED_TO_GUESTS, Account.VENUE_FEES, event.venueFees());
    addPair(entries, Account.OWED_TO_GUESTS, Account.MARGIN, event.margin());
    return PostingRequestedEvent.builder()
      .exchangeId(event.publicId())
      .reference(event.reference())
      .description(PAYOUT)
      .entries(List.copyOf(entries))
      .build();
  }

  default PostingRequestedEvent toPostingRequest(VenueReturnPostingRequested event) {
    var entries = new ArrayList<PostingEntry>();
    addPair(entries, Account.OWED_TO_GUESTS, Account.VENUE, event.received());
    addPair(entries, Account.NETWORK_FEES, Account.VENUE, event.networkFee());
    addPair(entries, Account.OWED_TO_GUESTS, Account.NETWORK_FEES, event.networkFee());
    addPair(entries, Account.OWED_TO_GUESTS, Account.MARGIN, event.leftover());
    return PostingRequestedEvent.builder()
      .exchangeId(event.publicId())
      .reference(event.reference())
      .description(VENUE_RETURN)
      .entries(List.copyOf(entries))
      .build();
  }

  default PostingRequestedEvent toPostingRequest(RefundPostingRequested event) {
    var source = event.fromHoldingWallet() ? Account.HOLDING_WALLET : Account.CUSTODY;
    var entries = new ArrayList<PostingEntry>();
    entries.add(entry(Account.OWED_TO_GUESTS, Side.DEBIT, event.deposit()));
    entries.add(entry(source, Side.CREDIT, event.sent()));
    if (event.withheld().isPositive()) {
      entries.add(entry(Account.NETWORK_FEES, Side.CREDIT, event.withheld()));
    }
    var fee = event.networkFee();
    if (fee != null) {
      addPair(entries, Account.NETWORK_FEES, source, fee);
    }
    return PostingRequestedEvent.builder()
      .exchangeId(event.publicId())
      .reference(event.reference())
      .description(REFUND)
      .entries(List.copyOf(entries))
      .build();
  }

  default RequestTransferCommand toTransferRequest(RefundRequested event) {
    var purpose = event.fromHoldingWallet() ? TransferPurpose.REFUND_FROM_HOLDING : TransferPurpose.REFUND;
    return new RequestTransferCommand(event.reference(), purpose, event.publicId(),
      toAssetCode(event.amount().asset()), event.amount().value(), event.destinationAddress(), null, null);
  }

  default RequestTransferCommand toTransferRequest(HoldingMoveRequested event) {
    return new RequestTransferCommand(event.reference(), TransferPurpose.MOVE_TO_HOLDING, event.publicId(),
      toAssetCode(event.amount().asset()), event.amount().value(), null, null, null);
  }

  default PostingRequestedEvent toPostingRequest(HoldingPostingRequested event) {
    var entries = new ArrayList<PostingEntry>();
    addPair(entries, Account.HOLDING_WALLET, Account.CUSTODY, event.moved());
    addPair(entries, Account.OWED_TO_GUESTS, Account.NETWORK_FEES, event.withheld());
    var fee = event.networkFee();
    if (fee != null) {
      addPair(entries, Account.NETWORK_FEES, Account.CUSTODY, fee);
    }
    return PostingRequestedEvent.builder()
      .exchangeId(event.publicId())
      .reference(event.reference())
      .description(HOLDING_MOVE)
      .entries(List.copyOf(entries))
      .build();
  }

  default ReleaseDepositAddressCommand toReleaseCommand(DepositAddressReleaseRequested event) {
    return new ReleaseDepositAddressCommand(event.publicId());
  }

  default WithdrawCommand toWithdrawCommand(PayoutRequested event) {
    return new WithdrawCommand(event.publicId(), event.reference(), toVenueAsset(event.amount().asset()),
      event.amount().value(), event.recipientAddress());
  }

  default WithdrawCommand toWithdrawCommand(VenueReturnRequested event) {
    return new WithdrawCommand(event.publicId(), event.reference(), toVenueAsset(event.amount().asset()),
      event.amount().value(), event.refundAddress());
  }

  default PlaceVenueOrderCommand toPlaceOrderCommand(VenueOrderRequested event) {
    return new PlaceVenueOrderCommand(event.publicId(), event.reference(), toVenueAsset(event.amount().asset()),
      event.amount().value(), toVenueAsset(event.receiveAsset()));
  }

  default RequestTransferCommand toTransferRequest(SweepRequested event) {
    return new RequestTransferCommand(event.reference(), TransferPurpose.SWEEP_TO_VENUE, event.publicId(),
      toAssetCode(event.amount().asset()), event.amount().value(), event.destinationAddress(), null, null);
  }

  default WatchDepositCommand toWatchRequest(VenueCreditRequested event) {
    return new WatchDepositCommand(event.publicId(), event.reference(), toVenueAsset(event.asset()),
      event.transactionHash());
  }

  @ValueMapping(target = "USDT_ERC20", source = "USDT")
  @ValueMapping(target = "USDC_ERC20", source = "USDC")
  AssetCode toAssetCode(Asset asset);

  com.cryptoswap.venue.api.model.Asset toVenueAsset(Asset asset);

  default PostingRequestedEvent toPostingRequest(UnassignedDepositPostingRequested event) {
    return PostingRequestedEvent.builder()
      .depositAddress(event.depositAddress())
      .reference(event.reference())
      .description(event.description())
      .entries(event.entries().stream()
        .map(entry -> entry(Account.valueOf(entry.account().name()), Side.valueOf(entry.side().name()),
          entry.amount()))
        .toList())
      .build();
  }

  default PostingRequestedEvent toPostingRequest(WriteOffPostingRequested event) {
    return PostingRequestedEvent.builder()
      .exchangeId(event.exchangeId())
      .depositAddress(event.depositAddress())
      .reference(event.reference())
      .description(event.description())
      .entries(event.entries().stream()
        .map(entry -> entry(Account.valueOf(entry.account().name()), Side.valueOf(entry.side().name()),
          entry.amount()))
        .toList())
      .build();
  }

  default RequestTransferCommand toTransferRequest(UnassignedDepositReturnRequested event) {
    return new RequestTransferCommand(event.reference(), TransferPurpose.RETURN_DEPOSIT, null,
      toAssetCode(event.amount().asset()), event.amount().value(), event.destinationAddress(), event.transferId(),
      event.depositAddress());
  }

  default PostingRequestedEvent toPostingRequest(ExtraDepositPostingRequested event) {
    return PostingRequestedEvent.builder()
      .exchangeId(event.publicId())
      .reference(event.reference())
      .description(event.description())
      .entries(event.entries().stream()
        .map(entry -> entry(Account.valueOf(entry.account().name()), Side.valueOf(entry.side().name()),
          entry.amount()))
        .toList())
      .build();
  }

  default RequestTransferCommand toTransferRequest(ExtraDepositReturnRequested event) {
    return new RequestTransferCommand(event.reference(), TransferPurpose.RETURN_DEPOSIT, event.publicId(),
      toAssetCode(event.amount().asset()), event.amount().value(), event.destinationAddress(), event.transferId(),
      event.depositAddress());
  }

  private void addPair(List<PostingEntry> entries, Account debited, Account credited, CryptoAmount amount) {
    if (amount.isPositive()) {
      entries.add(entry(debited, Side.DEBIT, amount));
      entries.add(entry(credited, Side.CREDIT, amount));
    }
  }

  private PostingEntry entry(Account account, Side side, CryptoAmount amount) {
    return new PostingEntry(account, side, toLedgerAsset(amount.asset()), amount.value());
  }
}
