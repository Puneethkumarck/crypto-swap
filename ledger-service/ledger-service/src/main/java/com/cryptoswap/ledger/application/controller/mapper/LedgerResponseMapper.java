package com.cryptoswap.ledger.application.controller.mapper;

import com.cryptoswap.ledger.api.model.AccountBalanceResponse;
import com.cryptoswap.ledger.api.model.PostingEntry;
import com.cryptoswap.ledger.api.model.PostingPageResponse;
import com.cryptoswap.ledger.api.model.PostingResponse;
import com.cryptoswap.ledger.domain.common.model.Asset;
import com.cryptoswap.ledger.domain.posting.model.core.Account;
import com.cryptoswap.ledger.domain.posting.model.core.AccountBalance;
import com.cryptoswap.ledger.domain.posting.model.core.Entry;
import com.cryptoswap.ledger.domain.posting.model.core.Posting;
import com.cryptoswap.ledger.domain.posting.model.core.PostingPage;
import org.jspecify.annotations.Nullable;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper
public interface LedgerResponseMapper {

  @Nullable
  Account toDomain(com.cryptoswap.ledger.api.model.@Nullable Account account);

  @Nullable
  Asset toDomain(com.cryptoswap.ledger.api.model.@Nullable Asset asset);

  @Mapping(target = "asset", source = "balance.asset")
  @Mapping(target = "balance", source = "balance.value")
  AccountBalanceResponse toResponse(AccountBalance balance);

  @Mapping(target = "postingId", source = "publicId")
  PostingResponse toResponse(Posting posting);

  @Mapping(target = "asset", source = "amount.asset")
  @Mapping(target = "amount", source = "amount.value")
  PostingEntry toResponse(Entry entry);

  PostingPageResponse toResponse(PostingPage page);
}
