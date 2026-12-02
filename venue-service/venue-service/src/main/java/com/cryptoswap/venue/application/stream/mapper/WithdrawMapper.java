package com.cryptoswap.venue.application.stream.mapper;

import com.cryptoswap.venue.api.model.WithdrawCommand;
import com.cryptoswap.venue.domain.common.model.Asset;
import com.cryptoswap.venue.domain.common.model.CryptoAmount;
import com.cryptoswap.venue.domain.withdrawal.model.events.RequestWithdrawal;
import java.math.BigDecimal;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

// The amount travels as a number beside its Asset; the domain holds it as a CryptoAmount, which
// refuses more decimal places than the Asset has.
@Mapper
public interface WithdrawMapper {

  @Mapping(target = "amount", expression = "java(amountOf(command.amount(), toAsset(command.asset())))")
  RequestWithdrawal toDomain(WithdrawCommand command);

  Asset toAsset(com.cryptoswap.venue.api.model.Asset asset);

  default CryptoAmount amountOf(BigDecimal value, Asset asset) {
    return new CryptoAmount(value, asset);
  }
}
