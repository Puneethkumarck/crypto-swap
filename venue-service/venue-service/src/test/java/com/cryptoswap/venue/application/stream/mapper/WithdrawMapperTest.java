package com.cryptoswap.venue.application.stream.mapper;

import static com.cryptoswap.venue.api.model.WithdrawalContractFixtures.WITHDRAW_ETH_COMMAND;
import static com.cryptoswap.venue.api.model.WithdrawalContractFixtures.withdrawCommandBuilder;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cryptoswap.venue.domain.common.model.Asset;
import com.cryptoswap.venue.domain.common.model.CryptoAmount;
import com.cryptoswap.venue.domain.withdrawal.model.events.RequestWithdrawal;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;

class WithdrawMapperTest {

  private final WithdrawMapper mapper = Mappers.getMapper(WithdrawMapper.class);

  @Test
  void shouldMapTheCommandToARequestForTheAmountInItsAsset() {
    // when
    var request = mapper.toDomain(WITHDRAW_ETH_COMMAND);

    // then
    assertThat(request).isEqualTo(new RequestWithdrawal(WITHDRAW_ETH_COMMAND.exchangeId(),
      WITHDRAW_ETH_COMMAND.idempotencyReference(), new CryptoAmount(new BigDecimal("0.5"), Asset.ETH),
      WITHDRAW_ETH_COMMAND.address()));
  }

  @Test
  void shouldRefuseAnAmountFinerThanItsAsset() {
    // given
    var command = withdrawCommandBuilder().asset(com.cryptoswap.venue.api.model.Asset.USDT)
      .amount(new BigDecimal("10.1234567")).build();

    // when / then
    assertThatThrownBy(() -> mapper.toDomain(command))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("USDT has 6 decimals, got 10.1234567");
  }
}
