package com.cryptoswap.exchange.infrastructure.client.ledger.mapper;

import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import com.cryptoswap.exchange.domain.exchange.model.ledger.Posting;
import com.cryptoswap.exchange.domain.exchange.model.ledger.PostingEntry;
import com.cryptoswap.exchange.domain.exchange.model.ledger.PostingPage;
import com.cryptoswap.ledger.api.model.PostingPageResponse;
import com.cryptoswap.ledger.api.model.PostingResponse;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

// ledger-service's page of Postings as the domain reads it. An amount keeps its Asset; one with more decimal places
// than its Asset has is refused by CryptoAmount.
@Mapper(imports = CryptoAmount.class)
public interface LedgerPostingMapper {

  @Mapping(target = "total", source = "totalItems")
  PostingPage toDomain(PostingPageResponse page);

  Posting toDomain(PostingResponse posting);

  @Mapping(target = "amount", expression = "java(new CryptoAmount(entry.amount(), toDomain(entry.asset())))")
  PostingEntry toDomain(com.cryptoswap.ledger.api.model.PostingEntry entry);

  com.cryptoswap.exchange.domain.common.model.Asset toDomain(com.cryptoswap.ledger.api.model.Asset asset);
}
