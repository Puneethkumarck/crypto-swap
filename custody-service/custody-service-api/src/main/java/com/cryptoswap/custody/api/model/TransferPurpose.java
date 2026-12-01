package com.cryptoswap.custody.api.model;

// Why coins leave custody, which decides the wallet they leave from and where they go.
// SWEEP_TO_VENUE, REFUND and RETURN_DEPOSIT send from the Asset's wallet to the request's
// address; MOVE_TO_HOLDING sends from it to the holding wallet (ADR-0004), so the request names no
// address; REFUND_FROM_HOLDING sends from the holding wallet to the request's address.
// RETURN_DEPOSIT returns one deposit, named by the vendor's transfer ID and its Deposit Address,
// with or without an Exchange.
public enum TransferPurpose {
  SWEEP_TO_VENUE, REFUND, MOVE_TO_HOLDING, REFUND_FROM_HOLDING, RETURN_DEPOSIT
}
