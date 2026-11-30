package com.cryptoswap.compliance.domain.screening;

import com.cryptoswap.compliance.domain.common.model.Asset;

public interface ScreeningProvider {

  ScreeningResult screenAddress(Asset asset, String address);
}
