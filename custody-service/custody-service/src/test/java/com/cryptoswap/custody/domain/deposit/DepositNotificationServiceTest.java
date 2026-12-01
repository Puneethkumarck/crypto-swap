package com.cryptoswap.custody.domain.deposit;

import static com.cryptoswap.custody.test.fixtures.AddressFixtures.SOME_ETH_ADDRESS;
import static com.cryptoswap.custody.test.fixtures.DepositFixtures.ETH_NOTICE;
import static com.cryptoswap.custody.test.fixtures.DepositFixtures.credit;
import static com.cryptoswap.custody.test.fixtures.DepositFixtures.deposit;
import static com.cryptoswap.custody.test.fixtures.DepositFixtures.eth;
import static com.cryptoswap.custody.test.fixtures.DepositFixtures.seenDeposit;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;

import com.cryptoswap.custody.domain.exceptions.WebhookSignatureException;
import com.cryptoswap.custody.domain.wallet.Wallet;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class DepositNotificationServiceTest {

  private static final byte[] BODY = "{\"type\":\"transfer\"}".getBytes(StandardCharsets.UTF_8);
  private static final String SIGNATURE = "ab".repeat(32);

  @Mock
  private Wallet wallet;

  @Mock
  private DepositCommandHandler handler;

  @InjectMocks
  private DepositNotificationService service;

  @Test
  void shouldRecordTheTransferAsTheVendorReportsIt() {
    // given
    var transfer = deposit(0, credit(SOME_ETH_ADDRESS, eth("0.5")));
    var notified = seenDeposit(SOME_ETH_ADDRESS, eth("0.5"), null, 0).notified();
    given(wallet.readTransferNotice(BODY, SIGNATURE)).willReturn(Optional.of(ETH_NOTICE));
    given(wallet.fetchTransfer(ETH_NOTICE)).willReturn(transfer);
    given(handler.record(transfer)).willReturn(List.of(notified));

    // when
    var actual = service.receive(BODY, SIGNATURE);

    // then
    assertThat(actual).containsExactly(notified);
  }

  @Test
  void shouldFetchNothingForAWebhookAboutNoTransferOfOurs() {
    // given
    given(wallet.readTransferNotice(BODY, SIGNATURE)).willReturn(Optional.empty());

    // when
    var actual = service.receive(BODY, SIGNATURE);

    // then
    assertThat(actual).isEmpty();
    then(wallet).should().readTransferNotice(BODY, SIGNATURE);
    then(wallet).shouldHaveNoMoreInteractions();
    then(handler).shouldHaveNoInteractions();
  }

  @Test
  void shouldFetchNothingForAWebhookWithoutAValidSignature() {
    // given
    given(wallet.readTransferNotice(BODY, null)).willThrow(WebhookSignatureException.missing());

    // when / then
    assertThatThrownBy(() -> service.receive(BODY, null)).isInstanceOf(WebhookSignatureException.class);
    then(wallet).shouldHaveNoMoreInteractions();
    then(handler).shouldHaveNoInteractions();
  }
}
