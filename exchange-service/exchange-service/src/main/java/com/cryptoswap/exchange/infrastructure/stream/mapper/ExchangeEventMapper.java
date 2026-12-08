package com.cryptoswap.exchange.infrastructure.stream.mapper;

import com.cryptoswap.compliance.api.model.DepositScreeningRequest;
import com.cryptoswap.custody.api.model.AssetCode;
import com.cryptoswap.custody.api.model.ReleaseDepositAddressCommand;
import com.cryptoswap.custody.api.model.RequestTransferCommand;
import com.cryptoswap.custody.api.model.TransferPurpose;
import com.cryptoswap.exchange.api.model.ExchangeStatusChangedEvent;
import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import com.cryptoswap.exchange.domain.exchange.model.events.DepositAddressReleaseRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.DepositPostingRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.DepositScreeningRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.ExchangeStatusChanged;
import com.cryptoswap.exchange.domain.exchange.model.events.HoldingMoveRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.HoldingPostingRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.PayoutPostingRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.PayoutRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.RefundPostingRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.RefundRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.SweepPostingRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.SweepRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.VenueCreditRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.VenueOrderPostingRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.VenueOrderRequested;
import com.cryptoswap.exchange.domain.unassigneddeposit.model.events.UnassignedDepositPostingRequested;
import com.cryptoswap.exchange.domain.unassigneddeposit.model.events.UnassignedDepositReturnRequested;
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

// The Exchange's and the unassigned deposit's domain events as the contracts they are published as: the Exchange's
// own Status change, and the requests other services own (ADR-0014). A Status, an Asset and an account map by their
// names.
@Mapper
public interface ExchangeEventMapper {

  String DEPOSIT_RECEIVED = "Deposit received";
  String SWEEP_TO_VENUE = "Sweep to the Venue";
  String VENUE_ORDER = "Venue Order %d";
  String PAYOUT = "Payout to the Guest";
  String REFUND = "Refund to the Guest";
  String HOLDING_MOVE = "Move to the holding wallet";

  @Mapping(target = "exchangeId", source = "publicId")
  ExchangeStatusChangedEvent toEvent(ExchangeStatusChanged event);

  @Mapping(target = "exchangeId", source = "publicId")
  @Mapping(target = "asset", source = "amount.asset")
  @Mapping(target = "amount", source = "amount.value")
  DepositScreeningRequest toScreeningRequest(DepositScreeningRequested event);

  com.cryptoswap.compliance.api.model.Asset toComplianceAsset(Asset asset);

  com.cryptoswap.ledger.api.model.Asset toLedgerAsset(Asset asset);

  // The amount received is at custody (a debit) and owed to the Guest (a credit), in its own Asset.
  default PostingRequestedEvent toPostingRequest(DepositPostingRequested event) {
    return PostingRequestedEvent.builder()
      .exchangeId(event.publicId())
      .reference(event.reference())
      .description(DEPOSIT_RECEIVED)
      .entries(List.of(entry(Account.CUSTODY, Side.DEBIT, event.amount()),
        entry(Account.OWED_TO_GUESTS, Side.CREDIT, event.amount())))
      .build();
  }

  // The sweep moves the amount from custody to the Venue (ADR-0002); the network fee custody paid on top of it is an
  // expense, in its own Asset (ETH for an ERC-20 sweep), so the Posting balances per Asset.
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

  // A Venue Order's fill and leftover (#26). The amount sold leaves what is owed to the Guest and the Venue, and its
  // gross proceeds come back to both in the Asset received; the Venue's fee, taken from the proceeds, is an expense,
  // and the leftover, which no further order can sell, leaves what is owed to the Guest and is kept as Margin. A
  // figure of zero gets no entries, so the Posting balances per Asset with every amount positive.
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

  // The confirmed payout (#28), in the Asset received. What the Guest received leaves what is owed to them and the
  // Venue; the network fee the Venue took from the amount withdrawn is an expense paid from the Venue. The Guest bears
  // that fee and the Venue fees the fill Postings paid, so both are withheld from what is owed to the Guest and
  // credited to their fee accounts, which then net to the fees we bear ourselves (#126). The rest of what was owed to
  // the Guest is kept as Margin, so nothing is left owed to the Guest. A figure of zero gets no entries.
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

  // The confirmed refund (#30), as #119 records the return of an unassigned deposit. The deposit is no longer owed to
  // the Guest; the amount sent leaves custody, and the amount withheld for the network fee is kept against it, both
  // in the deposit's Asset; the fee custody-service reported is an expense paid from custody, in its own Asset (ETH
  // for an ERC-20 refund). No Margin is taken. A figure of zero gets no entries. A refund from the holding wallet
  // (#34) leaves the holding wallet in place of custody, and its deposit figure is the amount moved there.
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

  // custody-service's request to send the refund to the Refund Address, from custody, the network fee on top (#30),
  // or once the deposit moved to the holding wallet, from there (#34).
  default RequestTransferCommand toTransferRequest(RefundRequested event) {
    var purpose = event.fromHoldingWallet() ? TransferPurpose.REFUND_FROM_HOLDING : TransferPurpose.REFUND;
    return new RequestTransferCommand(event.reference(), purpose, event.publicId(),
      toAssetCode(event.amount().asset()), event.amount().value(), event.destinationAddress(), null, null);
  }

  // custody-service's request to move an unclaimed deposit from custody to the holding wallet, which custody-service
  // knows, so no destination is sent; the network fee on top (#34, ADR-0004).
  default RequestTransferCommand toTransferRequest(HoldingMoveRequested event) {
    return new RequestTransferCommand(event.reference(), TransferPurpose.MOVE_TO_HOLDING, event.publicId(),
      toAssetCode(event.amount().asset()), event.amount().value(), null, null, null);
  }

  // The confirmed move to the holding wallet (#34). The amount moved leaves custody for the holding wallet and is still
  // owed to the Guest; the amount withheld from the Guest for the network fee, in the deposit's Asset, is no longer
  // owed and is kept against the fee; the fee custody-service reported is an expense paid from custody, in its own
  // Asset (ETH for an ERC-20 move). A figure of zero gets no entries.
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

  // custody-service's request to return the Deposit Address the Exchange held to the pool, once its cooldown ended
  // (#33); it asks for no result (ADR-0029).
  default ReleaseDepositAddressCommand toReleaseCommand(DepositAddressReleaseRequested event) {
    return new ReleaseDepositAddressCommand(event.publicId());
  }

  // venue-service's request to withdraw the payout to the Recipient Address.
  default WithdrawCommand toWithdrawCommand(PayoutRequested event) {
    return new WithdrawCommand(event.publicId(), event.reference(), toVenueAsset(event.amount().asset()),
      event.amount().value(), event.recipientAddress());
  }

  // venue-service's request to place a Venue Order: sell the amount for the Asset to receive.
  default PlaceVenueOrderCommand toPlaceOrderCommand(VenueOrderRequested event) {
    return new PlaceVenueOrderCommand(event.publicId(), event.reference(), toVenueAsset(event.amount().asset()),
      event.amount().value(), toVenueAsset(event.receiveAsset()));
  }

  // custody-service's request to send the amount received to the Venue's funding address.
  default RequestTransferCommand toTransferRequest(SweepRequested event) {
    return new RequestTransferCommand(event.reference(), TransferPurpose.SWEEP_TO_VENUE, event.publicId(),
      toAssetCode(event.amount().asset()), event.amount().value(), event.destinationAddress(), null, null);
  }

  // venue-service's request to report when the Venue has credited the sweep's transaction.
  default WatchDepositCommand toWatchRequest(VenueCreditRequested event) {
    return new WatchDepositCommand(event.publicId(), event.reference(), toVenueAsset(event.asset()),
      event.transactionHash());
  }

  @ValueMapping(target = "USDT_ERC20", source = "USDT")
  @ValueMapping(target = "USDC_ERC20", source = "USDC")
  AssetCode toAssetCode(Asset asset);

  com.cryptoswap.venue.api.model.Asset toVenueAsset(Asset asset);

  // An unassigned deposit's Posting names no Exchange, only its Deposit Address (ADR-0014, #44).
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

  // The return of a deposit no Exchange holds: custody-service sends the amount to the destination, from the deposit
  // named by its vendor transfer ID and Deposit Address, the network fee on top.
  default RequestTransferCommand toTransferRequest(UnassignedDepositReturnRequested event) {
    return new RequestTransferCommand(event.reference(), TransferPurpose.RETURN_DEPOSIT, null,
      toAssetCode(event.amount().asset()), event.amount().value(), event.destinationAddress(), event.transferId(),
      event.depositAddress());
  }

  // A debit and its credit of the amount, unless it is zero.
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
