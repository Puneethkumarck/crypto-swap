package com.cryptoswap.exchange.application.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

// Refreshes the outbox.records gauge, which the alerts on failed and long-unsent outbox entries read.
// It only reads, so every replica may run it; no lock is needed.
@Configuration(proxyBeanMethods = false)
@EnableScheduling
public class SchedulingConfiguration {
}
