package com.cryptoswap.ledger.domain.posting;

import com.cryptoswap.ledger.domain.posting.model.core.NetBalance;
import com.cryptoswap.ledger.domain.posting.model.core.Posting;
import com.cryptoswap.ledger.domain.posting.model.core.PostingPage;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PostingRepository {

  // Saves the Posting at once. A Posting whose reference another transaction saved first throws
  // DuplicateReferenceException.
  Posting save(Posting posting);

  Optional<Posting> findByReference(String reference);

  PostingPage findByExchangeId(UUID exchangeId, int page, int size);

  // Debits minus credits per account and Asset, for every pair with at least one entry.
  List<NetBalance> findNetBalances();
}
