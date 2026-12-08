package com.cryptoswap.ledger.domain.posting;

import com.cryptoswap.ledger.domain.posting.model.core.PostingRefusal;
import java.util.Optional;

public interface PostingRefusalRepository {

  PostingRefusal save(PostingRefusal refusal);

  Optional<PostingRefusal> findByReference(String reference);
}
