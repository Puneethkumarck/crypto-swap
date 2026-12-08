package com.cryptoswap.exchange.application.config;

import com.cryptoswap.exchange.domain.exchange.model.core.AddressCooldown;
import com.cryptoswap.exchange.domain.exchange.model.core.ApprovalThreshold;
import com.cryptoswap.exchange.domain.exchange.model.core.ApprovalTimeout;
import com.cryptoswap.exchange.domain.exchange.model.core.DepositWindow;
import com.cryptoswap.exchange.domain.exchange.model.core.HoldingMoveDelay;
import com.cryptoswap.exchange.domain.exchange.model.core.LateDepositWindow;
import com.cryptoswap.exchange.domain.exchange.model.core.PayoutTimeout;
import com.cryptoswap.exchange.domain.exchange.model.core.PostingTimeout;
import com.cryptoswap.exchange.domain.exchange.model.core.RefundTimeout;
import com.cryptoswap.exchange.domain.exchange.model.core.RequiredConfirmations;
import com.cryptoswap.exchange.domain.exchange.model.core.ScreeningTimeout;
import com.cryptoswap.exchange.domain.exchange.model.core.SweepTimeout;
import com.cryptoswap.exchange.domain.exchange.model.core.VenueCreditTimeout;
import com.cryptoswap.exchange.domain.exchange.model.core.VenueOrderCap;
import com.cryptoswap.exchange.domain.exchange.model.core.VenueOrderTimeout;
import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
public class ExchangeCreationConfiguration {

  @Bean
  Clock clock() {
    return Clock.systemUTC();
  }

  @Bean
  DepositWindow depositWindow(ExchangeProperties properties) {
    return new DepositWindow(properties.depositWindow());
  }

  @Bean
  PostingTimeout postingTimeout(ExchangeProperties properties) {
    return new PostingTimeout(properties.postingTimeout());
  }

  @Bean
  ScreeningTimeout screeningTimeout(ExchangeProperties properties) {
    return new ScreeningTimeout(properties.screeningTimeout());
  }

  @Bean
  SweepTimeout sweepTimeout(ExchangeProperties properties) {
    return new SweepTimeout(properties.sweepTimeout());
  }

  @Bean
  VenueCreditTimeout venueCreditTimeout(ExchangeProperties properties) {
    return new VenueCreditTimeout(properties.venueCreditTimeout());
  }

  @Bean
  VenueOrderTimeout venueOrderTimeout(ExchangeProperties properties) {
    return new VenueOrderTimeout(properties.venueOrderTimeout());
  }

  @Bean
  PayoutTimeout payoutTimeout(ExchangeProperties properties) {
    return new PayoutTimeout(properties.payoutTimeout());
  }

  @Bean
  RefundTimeout refundTimeout(ExchangeProperties properties) {
    return new RefundTimeout(properties.refundTimeout());
  }

  @Bean
  ApprovalThreshold approvalThreshold(ExchangeProperties properties) {
    return new ApprovalThreshold(properties.approvalThreshold());
  }

  @Bean
  ApprovalTimeout approvalTimeout(ExchangeProperties properties) {
    return new ApprovalTimeout(properties.approvalTimeout());
  }

  @Bean
  VenueOrderCap venueOrderCap(ExchangeProperties properties) {
    return new VenueOrderCap(properties.maxVenueOrders());
  }

  @Bean
  LateDepositWindow lateDepositWindow(ExchangeProperties properties) {
    return new LateDepositWindow(properties.lateDepositWindow());
  }

  @Bean
  AddressCooldown addressCooldown(ExchangeProperties properties) {
    return new AddressCooldown(properties.depositAddressCooldown());
  }

  @Bean
  HoldingMoveDelay holdingMoveDelay(ExchangeProperties properties) {
    return new HoldingMoveDelay(properties.holdingMoveDelay());
  }

  @Bean
  RequiredConfirmations requiredConfirmations(DepositConfirmationsProperties properties) {
    return new RequiredConfirmations(properties.required());
  }
}
