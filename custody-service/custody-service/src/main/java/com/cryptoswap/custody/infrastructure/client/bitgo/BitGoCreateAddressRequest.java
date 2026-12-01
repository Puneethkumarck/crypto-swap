package com.cryptoswap.custody.infrastructure.client.bitgo;

// The label BitGo shows for the address; it names no Exchange.
public record BitGoCreateAddressRequest(String label) {
}
