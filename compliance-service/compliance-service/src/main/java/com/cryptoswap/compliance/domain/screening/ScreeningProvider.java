package com.cryptoswap.compliance.domain.screening;

import com.cryptoswap.compliance.domain.common.model.Asset;
import com.cryptoswap.compliance.domain.screening.model.core.DepositTransaction;
import com.cryptoswap.compliance.domain.screening.model.core.ScreeningResult;
import java.util.UUID;

public interface ScreeningProvider {

  ScreeningResult screenAddress(Asset asset, String address);

  ScreeningResult screenDeposit(UUID exchangeId, DepositTransaction transaction);
}
