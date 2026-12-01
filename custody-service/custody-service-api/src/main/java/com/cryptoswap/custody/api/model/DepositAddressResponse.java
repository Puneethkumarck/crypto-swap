package com.cryptoswap.custody.api.model;

import java.util.UUID;

public record DepositAddressResponse(UUID exchangeId, AssetCode asset, String address) {
}
