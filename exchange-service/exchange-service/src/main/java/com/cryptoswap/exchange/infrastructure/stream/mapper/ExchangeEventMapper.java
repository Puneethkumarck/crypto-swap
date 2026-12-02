package com.cryptoswap.exchange.infrastructure.stream.mapper;

import com.cryptoswap.compliance.api.model.DepositScreeningRequest;
import com.cryptoswap.exchange.api.model.ExchangeStatusChangedEvent;
import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import com.cryptoswap.exchange.domain.exchange.model.events.DepositPostingRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.DepositScreeningRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.ExchangeStatusChanged;
import com.cryptoswap.ledger.api.model.Account;
import com.cryptoswap.ledger.api.model.PostingEntry;
import com.cryptoswap.ledger.api.model.PostingRequestedEvent;
import com.cryptoswap.ledger.api.model.Side;
import java.util.List;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

// The Exchange's domain events as the contracts they are published as: its own Status change, and the requests
// other services own (ADR-0014). A Status and an Asset map by their names.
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

  private PostingEntry entry(Account account, Side side, CryptoAmount amount) {
    return new PostingEntry(account, side, toLedgerAsset(amount.asset()), amount.value());
  }
}
