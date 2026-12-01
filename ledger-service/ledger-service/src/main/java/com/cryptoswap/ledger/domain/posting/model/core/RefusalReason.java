package com.cryptoswap.ledger.domain.posting.model.core;

public enum RefusalReason {
  // For at least one Asset, the debits differ from the credits.
  UNBALANCED,
  // An amount has more decimal places than its Asset allows.
  AMOUNT_EXCEEDS_ASSET_DECIMALS
}
