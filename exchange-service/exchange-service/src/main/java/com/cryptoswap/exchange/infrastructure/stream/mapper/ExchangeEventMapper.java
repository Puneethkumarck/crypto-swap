package com.cryptoswap.exchange.infrastructure.stream.mapper;

import com.cryptoswap.compliance.api.model.DepositScreeningRequest;
import com.cryptoswap.custody.api.model.AssetCode;
import com.cryptoswap.custody.api.model.RequestTransferCommand;
import com.cryptoswap.custody.api.model.TransferPurpose;
import com.cryptoswap.exchange.api.model.ExchangeStatusChangedEvent;
import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import com.cryptoswap.exchange.domain.exchange.model.events.DepositPostingRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.DepositScreeningRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.ExchangeStatusChanged;
import com.cryptoswap.exchange.domain.unassigneddeposit.model.events.UnassignedDepositPostingRequested;
import com.cryptoswap.exchange.domain.unassigneddeposit.model.events.UnassignedDepositReturnRequested;
import com.cryptoswap.ledger.api.model.Account;
import com.cryptoswap.ledger.api.model.PostingEntry;
import com.cryptoswap.ledger.api.model.PostingRequestedEvent;
import com.cryptoswap.ledger.api.model.Side;
import java.util.List;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

// The Exchange's and the unassigned deposit's domain events as the contracts they are published as: the Exchange's
// own Status change, and the requests other services own (ADR-0014). A Status, an Asset and an account map by their
// names.
@Mapper
public interface ExchangeEventMapper {

  String DEPOSIT_RECEIVED = "Deposit received";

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

  default AssetCode toAssetCode(Asset asset) {
    return switch (asset) {
      case BTC -> AssetCode.BTC;
      case ETH -> AssetCode.ETH;
      case USDT -> AssetCode.USDT_ERC20;
      case USDC -> AssetCode.USDC_ERC20;
    };
  }

  private PostingEntry entry(Account account, Side side, CryptoAmount amount) {
    return new PostingEntry(account, side, toLedgerAsset(amount.asset()), amount.value());
  }
}
