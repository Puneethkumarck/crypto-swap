package com.cryptoswap.compliance.domain.screening;

import com.cryptoswap.compliance.domain.common.model.Asset;
import com.cryptoswap.compliance.domain.screening.model.core.ScreeningResult;

public interface ScreeningProvider {

  ScreeningResult screenAddress(Asset asset, String address);
}
