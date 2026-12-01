package com.cryptoswap.ledger.domain.posting;

import com.cryptoswap.ledger.domain.posting.model.core.PostingRefusal;
import java.util.Optional;

public interface PostingRefusalRepository {

  // Saves the refusal at once. A refusal whose reference another transaction saved first throws
  // DuplicateReferenceException.
  PostingRefusal save(PostingRefusal refusal);

  Optional<PostingRefusal> findByReference(String reference);
}
