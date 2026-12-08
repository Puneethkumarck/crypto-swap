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

// The clock domain code reads time from (ADR-0011), the deposit window an Exchange is created with, the late-deposit
// window after it, the confirmations each Asset's deposit needs, and how long the Workflow waits for each result.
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

  // Refuses to start when the timeout is not positive.
  @Bean
  PostingTimeout postingTimeout(ExchangeProperties properties) {
    return new PostingTimeout(properties.postingTimeout());
  }

  // Refuses to start when the timeout is not positive.
  @Bean
  ScreeningTimeout screeningTimeout(ExchangeProperties properties) {
    return new ScreeningTimeout(properties.screeningTimeout());
  }

  // Refuses to start when the timeout is not positive.
  @Bean
  SweepTimeout sweepTimeout(ExchangeProperties properties) {
    return new SweepTimeout(properties.sweepTimeout());
  }

  // Refuses to start when the timeout is not positive.
  @Bean
  VenueCreditTimeout venueCreditTimeout(ExchangeProperties properties) {
    return new VenueCreditTimeout(properties.venueCreditTimeout());
  }

  // Refuses to start when the timeout is not positive.
  @Bean
  VenueOrderTimeout venueOrderTimeout(ExchangeProperties properties) {
    return new VenueOrderTimeout(properties.venueOrderTimeout());
  }

  // Refuses to start when the timeout is not positive.
  @Bean
  PayoutTimeout payoutTimeout(ExchangeProperties properties) {
    return new PayoutTimeout(properties.payoutTimeout());
  }

  // Refuses to start when the timeout is not positive.
  @Bean
  RefundTimeout refundTimeout(ExchangeProperties properties) {
    return new RefundTimeout(properties.refundTimeout());
  }

  // Refuses to start when the threshold is not above 0 and below 1.
  @Bean
  ApprovalThreshold approvalThreshold(ExchangeProperties properties) {
    return new ApprovalThreshold(properties.approvalThreshold());
  }

  // Refuses to start when the timeout is not positive.
  @Bean
  ApprovalTimeout approvalTimeout(ExchangeProperties properties) {
    return new ApprovalTimeout(properties.approvalTimeout());
  }

  // Refuses to start when the cap is not between 1 and 99.
  @Bean
  VenueOrderCap venueOrderCap(ExchangeProperties properties) {
    return new VenueOrderCap(properties.maxVenueOrders());
  }

  // Refuses to start when the window is not positive.
  @Bean
  LateDepositWindow lateDepositWindow(ExchangeProperties properties) {
    return new LateDepositWindow(properties.lateDepositWindow());
  }

  // Refuses to start when the cooldown is not positive.
  @Bean
  AddressCooldown addressCooldown(ExchangeProperties properties) {
    return new AddressCooldown(properties.depositAddressCooldown());
  }

  // Refuses to start when the holding-move delay is not positive.
  @Bean
  HoldingMoveDelay holdingMoveDelay(ExchangeProperties properties) {
    return new HoldingMoveDelay(properties.holdingMoveDelay());
  }

  // Refuses to start when an Asset has no count.
  @Bean
  RequiredConfirmations requiredConfirmations(DepositConfirmationsProperties properties) {
    return new RequiredConfirmations(properties.required());
  }
}
