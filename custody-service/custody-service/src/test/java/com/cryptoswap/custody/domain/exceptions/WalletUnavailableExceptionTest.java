package com.cryptoswap.custody.domain.exceptions;

import static org.assertj.core.api.Assertions.assertThat;

import com.cryptoswap.custody.domain.common.model.Asset;
import java.io.IOException;
import org.junit.jupiter.api.Test;

class WalletUnavailableExceptionTest {

  private static final IOException CAUSE = new IOException("connection refused");

  @Test
  void shouldNameTheAssetWhileIssuing() {
    // when
    var exception = WalletUnavailableException.whileIssuingAddress(Asset.BTC, CAUSE);

    // then
    assertThat(exception).hasMessage("The custody vendor could not issue an address for BTC").hasCause(CAUSE);
  }

  @Test
  void shouldNameTheAssetWhileVerifying() {
    // when
    var exception = WalletUnavailableException.whileVerifyingAddress(Asset.ETH, CAUSE);

    // then
    assertThat(exception).hasMessage("The custody vendor could not verify an address for ETH").hasCause(CAUSE);
  }
}
