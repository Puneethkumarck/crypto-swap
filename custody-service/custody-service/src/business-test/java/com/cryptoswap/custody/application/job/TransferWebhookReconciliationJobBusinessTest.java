package com.cryptoswap.custody.application.job;

import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.BTC_HOLDING_WEBHOOKS;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.BTC_WEBHOOKS;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.ETH_HOLDING_WEBHOOKS;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.ETH_WEBHOOKS;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.btcWebhooksNeeded;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.ethWebhooksNeeded;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.ourWebhook;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.cryptoswap.custody.BusinessTest;
import com.cryptoswap.custody.test.WireMockHolder;
import com.cryptoswap.custody.test.stubs.bitgo.AddWebhookCall;
import com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs;
import io.micrometer.core.instrument.MeterRegistry;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.ApplicationContext;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;

@TestPropertySource(properties = {
  "application.schedule.transfer-webhook-reconciliation.enabled=true",
  "application.schedule.transfer-webhook-reconciliation.initial-delay=PT0.2S",
  "application.schedule.transfer-webhook-reconciliation.fixed-delay=PT0.2S"})
class TransferWebhookReconciliationJobBusinessTest extends BusinessTest {

  private final MeterRegistry meterRegistry;
  private final JdbcTemplate jdbcTemplate;

  @Autowired
  TransferWebhookReconciliationJobBusinessTest(@LocalServerPort int port, ApplicationContext context,
    ObjectMapper objectMapper, MeterRegistry meterRegistry, JdbcTemplate jdbcTemplate) {
    super(port, context, objectMapper);
    this.meterRegistry = meterRegistry;
    this.jdbcTemplate = jdbcTemplate;
  }

  private boolean bothWalletsReconciled() {
    return bitGo.addedWebhooks(BTC_WEBHOOKS).size() == 2 && bitGo.addedWebhooks(ETH_WEBHOOKS).size() == 2
      && bitGo.addedWebhooks(BTC_HOLDING_WEBHOOKS).size() == 1 && bitGo.addedWebhooks(ETH_HOLDING_WEBHOOKS).size() == 1
      && meterRegistry.get(TransferWebhookReconciliationJob.FAILED).gauge().value() == 0;
  }

  @BeforeAll
  static void bitGoIsDownWhenTheServiceStarts() {
    WireMockHolder.server().resetAll();
    var bitGo = new BitGoStubs(JsonMapper.builder().build(), WireMockHolder.server());
    bitGo.stubListWebhooks(BTC_WEBHOOKS, HttpStatus.SERVICE_UNAVAILABLE);
    bitGo.stubListWebhooks(ETH_WEBHOOKS, HttpStatus.SERVICE_UNAVAILABLE);
    bitGo.stubListWebhooks(BTC_HOLDING_WEBHOOKS, HttpStatus.SERVICE_UNAVAILABLE);
    bitGo.stubListWebhooks(ETH_HOLDING_WEBHOOKS, HttpStatus.SERVICE_UNAVAILABLE);
  }

  @Test
  void shouldRegisterEachWalletsTransferWebhooksOnceBitGoRecovers() {
    // given
    bitGo.stubAddingTheNeededWebhooks();
    bitGo.stubListWebhooksReports(ETH_WEBHOOKS, List.of(List.of(), ethWebhooksNeeded()));
    bitGo.stubListWebhooksReports(BTC_WEBHOOKS, List.of(List.of(), btcWebhooksNeeded()));
    bitGo.stubListWebhooksReports(BTC_HOLDING_WEBHOOKS, List.of(List.of(), List.of(ourWebhook(0, false))));
    bitGo.stubListWebhooksReports(ETH_HOLDING_WEBHOOKS, List.of(List.of(), List.of(ourWebhook(0, true))));

    // when
    await().atMost(Duration.ofSeconds(30)).until(this::bothWalletsReconciled);

    // then
    assertThat(bitGo.addedWebhooks(BTC_WEBHOOKS))
      .containsExactly(new AddWebhookCall(BTC_WEBHOOKS, 0, false), new AddWebhookCall(BTC_WEBHOOKS, 2, false));
    assertThat(bitGo.addedWebhooks(ETH_WEBHOOKS))
      .containsExactly(new AddWebhookCall(ETH_WEBHOOKS, 0, true), new AddWebhookCall(ETH_WEBHOOKS, 12, true));
    assertThat(List.of(bitGo.addedWebhooks(BTC_HOLDING_WEBHOOKS), bitGo.addedWebhooks(ETH_HOLDING_WEBHOOKS)))
      .containsExactly(List.of(new AddWebhookCall(BTC_HOLDING_WEBHOOKS, 0, false)),
        List.of(new AddWebhookCall(ETH_HOLDING_WEBHOOKS, 0, true)));
    assertThat(jdbcTemplate.queryForList("SELECT name FROM shedlock", String.class))
      .containsExactly("transferWebhookReconciliationTask");
  }
}
