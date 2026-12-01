package com.cryptoswap.custody.domain.wallet;

// A transfer webhook the custody vendor holds on a wallet that calls our webhook route. It fires
// when a transfer reaches confirmations. usable: it can deliver every transfer we need from that
// wallet; a suspended webhook, or one that misses the wallet's token transfers, cannot.
public record TransferWebhook(int confirmations, boolean usable) {
}
