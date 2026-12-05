package com.cryptoswap.custody.application.config;

import com.cryptoswap.custody.domain.depositaddress.Pause;
import com.cryptoswap.custody.domain.depositaddress.model.core.PoolCapacities;
import com.cryptoswap.custody.domain.depositaddress.model.core.PoolLowLevels;
import com.cryptoswap.custody.domain.depositaddress.model.core.ReservationTimings;
import com.cryptoswap.custody.domain.exceptions.DepositAddressWaitException;
import com.cryptoswap.custody.domain.transfer.model.core.ConfirmationDeadline;
import com.cryptoswap.custody.domain.transfer.model.core.OverdueAlertAttempts;
import com.cryptoswap.custody.domain.transfer.model.core.TransferClaim;
import com.cryptoswap.custody.domain.webhook.model.core.ConfirmationThresholds;
import java.time.Clock;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
public class DomainConfiguration {

  // The one place the system clock is read; domain code takes this bean (ADR-0011).
  @Bean
  Clock clock() {
    return Clock.systemUTC();
  }

  @Bean
  PoolCapacities poolCapacities(DepositAddressPoolProperties properties) {
    return new PoolCapacities(properties.capacity());
  }

  @Bean
  PoolLowLevels poolLowLevels(DepositAddressPoolProperties properties, PoolCapacities capacities) {
    return PoolLowLevels.within(properties.lowLevel() == null ? Map.of() : properties.lowLevel(), capacities);
  }

  @Bean
  ReservationTimings reservationTimings(DepositAddressPoolProperties properties) {
    return new ReservationTimings(properties.claim(), properties.pollInterval());
  }

  @Bean
  TransferClaim transferClaim(TransferProperties properties) {
    return new TransferClaim(properties.claim());
  }

  @Bean
  ConfirmationDeadline confirmationDeadline(TransferProperties properties) {
    return new ConfirmationDeadline(properties.confirmationDeadline());
  }

  @Bean
  OverdueAlertAttempts overdueAlertAttempts(
    @Value("${application.schedule.transfer-confirmation-overdue.max-attempts:5}") int maxAttempts) {
    return new OverdueAlertAttempts(maxAttempts);
  }

  @Bean
  ConfirmationThresholds confirmationThresholds(DepositConfirmationsProperties properties) {
    return new ConfirmationThresholds(properties.required() == null ? Map.of() : properties.required());
  }

  @Bean
  Pause pause() {
    return duration -> {
      try {
        Thread.sleep(duration);
      } catch (InterruptedException e) {
        Thread.currentThread().interrupt();
        throw DepositAddressWaitException.interrupted(e);
      }
    };
  }
}
