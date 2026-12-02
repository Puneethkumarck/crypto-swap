package com.cryptoswap.custody.domain.exceptions;

import static org.assertj.core.api.Assertions.assertThat;

import com.cryptoswap.custody.domain.common.model.Asset;
import java.io.IOException;
import org.junit.jupiter.api.Test;

class WalletExceptionsTest {

  private static final IOException CAUSE = new IOException("connection refused");

  @Test
  void shouldNameTheAssetWhenTheVendorFailsWhileIssuing() {
    // when
    var exception = WalletServerException.whileIssuingAddress(Asset.BTC, CAUSE);

    // then
    // ADR-0019: answered 503, so not an InternalException, which always maps to 500.
    assertThat(exception).hasMessage("The custody vendor could not issue an address for BTC").hasCause(CAUSE)
      .isInstanceOf(RetryableException.class)
      .isNotInstanceOf(InternalException.class);
  }

  @Test
  void shouldNameTheAssetWhenTheVendorFailsWhileVerifying() {
    // when
    var exception = WalletServerException.whileVerifyingAddress(Asset.ETH, CAUSE);

    // then
    assertThat(exception).hasMessage("The custody vendor could not verify an address for ETH").hasCause(CAUSE);
  }

  @Test
  void shouldNameTheAssetWhenTheVendorRefusesToIssue() {
    // when
    var exception = WalletClientException.whileIssuingAddress(Asset.BTC, CAUSE);

    // then
    assertThat(exception).hasMessage("The custody vendor refused to issue an address for BTC").hasCause(CAUSE)
      .isNotInstanceOf(RetryableException.class)
      .isInstanceOf(InternalException.class);
  }

  @Test
  void shouldNameTheAssetWhenTheVendorRefusesToVerify() {
    // when
    var exception = WalletClientException.whileVerifyingAddress(Asset.ETH, CAUSE);

    // then
    assertThat(exception).hasMessage("The custody vendor refused to verify an address for ETH").hasCause(CAUSE);
  }

  @Test
  void shouldGiveTheReasonForAnUnexpectedResponse() {
    // when
    var exception = WalletResponseException.unexpectedResponse("no address");

    // then
    // ADR-0019: an answer we cannot use is unavailable, answered 503 and tried again.
    assertThat(exception).hasMessage("The custody vendor sent an unexpected response: no address")
      .isInstanceOf(RetryableException.class)
      .isNotInstanceOf(InternalException.class);
  }

  @Test
  void shouldNameTheRequestWhoseAnswerCouldNotBeRead() {
    // when
    var exception = WalletResponseException.unreadableAnswer("an issue for BTC", CAUSE);

    // then
    assertThat(exception)
      .hasMessage("The custody vendor sent an unexpected response: an unreadable answer to an issue for BTC")
      .hasCause(CAUSE)
      .isInstanceOf(RetryableException.class)
      .isNotInstanceOf(InternalException.class);
  }

  @Test
  void shouldNameTheWalletWhenTheVendorFailsWhileListingWebhooks() {
    // when
    var exception = WalletServerException.whileListingWebhooks("w1", CAUSE);

    // then
    assertThat(exception).hasMessage("The custody vendor could not list the webhooks of wallet w1").hasCause(CAUSE)
      .isInstanceOf(RetryableException.class);
  }

  @Test
  void shouldNameTheWalletWhenTheVendorFailsWhileAddingAWebhook() {
    // when
    var exception = WalletServerException.whileAddingWebhook("w1", CAUSE);

    // then
    assertThat(exception).hasMessage("The custody vendor could not add a webhook to wallet w1").hasCause(CAUSE);
  }

  @Test
  void shouldNameTheWalletWhenTheVendorRefusesToListWebhooks() {
    // when
    var exception = WalletClientException.whileListingWebhooks("w1", CAUSE);

    // then
    assertThat(exception).hasMessage("The custody vendor refused to list the webhooks of wallet w1").hasCause(CAUSE)
      .isInstanceOf(InternalException.class);
  }

  @Test
  void shouldNameTheWalletWhenTheVendorRefusesToAddAWebhook() {
    // when
    var exception = WalletClientException.whileAddingWebhook("w1", CAUSE);

    // then
    assertThat(exception).hasMessage("The custody vendor refused to add a webhook to wallet w1").hasCause(CAUSE);
  }
}
