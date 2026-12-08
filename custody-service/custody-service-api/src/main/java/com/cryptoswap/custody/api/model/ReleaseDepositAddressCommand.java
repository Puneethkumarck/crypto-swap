package com.cryptoswap.custody.api.model;

import java.util.UUID;
import jakarta.validation.constraints.NotNull;

public record ReleaseDepositAddressCommand(@NotNull UUID exchangeId) {
}
