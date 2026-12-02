package com.cryptoswap.venue.application.config;

import com.cryptoswap.venue.domain.depositwatch.model.core.DepositWatchLimits;
import com.cryptoswap.venue.domain.withdrawal.model.core.WithdrawalLimits;
import net.javacrumbs.shedlock.core.LockProvider;
import net.javacrumbs.shedlock.provider.jdbctemplate.JdbcTemplateLockProvider;
import net.javacrumbs.shedlock.spring.annotation.EnableSchedulerLock;
import javax.sql.DataSource;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.EnableScheduling;

// Scheduled jobs run on one replica at a time: each takes a ShedLock lock in the shedlock table,
// which a crashed holder releases when lockAtMostFor ends. The lock times are the database's, so
// replicas whose clocks drift agree on them.
@Configuration(proxyBeanMethods = false)
@EnableScheduling
@EnableSchedulerLock(defaultLockAtMostFor = "PT10M")
public class SchedulingConfig {

  @Bean
  LockProvider lockProvider(DataSource dataSource) {
    return new JdbcTemplateLockProvider(JdbcTemplateLockProvider.Configuration.builder()
      .withJdbcTemplate(new JdbcTemplate(dataSource))
      .usingDbTime()
      .build());
  }

  @Bean
  DepositWatchLimits depositWatchLimits(DepositWatchProperties properties) {
    return new DepositWatchLimits(properties.maxAttempts(), properties.watchesPerPoll());
  }

  @Bean
  WithdrawalLimits withdrawalLimits(WithdrawalConfirmationProperties properties) {
    return new WithdrawalLimits(properties.maxAttempts(), properties.withdrawalsPerPoll());
  }
}
