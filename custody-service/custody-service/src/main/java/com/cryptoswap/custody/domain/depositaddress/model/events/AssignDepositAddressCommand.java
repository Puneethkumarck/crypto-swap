package com.cryptoswap.custody.domain.depositaddress.model.events;

import com.cryptoswap.custody.domain.common.model.Asset;
import java.util.UUID;

public record AssignDepositAddressCommand(UUID exchangeId, Asset asset) {
}
