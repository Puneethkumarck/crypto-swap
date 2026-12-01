package com.cryptoswap.ledger.api.model;

// Why a Posting request was refused.
public enum RefusalReason {
  // For at least one Asset, the debits differ from the credits.
  UNBALANCED,
  // An amount has more decimal places than its Asset allows.
  AMOUNT_EXCEEDS_ASSET_DECIMALS
}
