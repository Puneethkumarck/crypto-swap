package com.cryptoswap.ledger;

import static org.springframework.boot.test.context.SpringBootTest.WebEnvironment.RANDOM_PORT;

import com.cryptoswap.ledger.client.DefaultLedgerServiceClient;
import com.cryptoswap.ledger.client.LedgerServiceClient;
import com.cryptoswap.ledger.client.LedgerServiceClientAutoConfiguration;
import com.cryptoswap.ledger.test.TestcontainersConfiguration;
import com.cryptoswap.ledger.test.kafka.KafkaTestClient;
import tools.jackson.databind.json.JsonMapper;
import org.junit.jupiter.api.AfterEach;
import org.springframework.boot.kafka.autoconfigure.KafkaConnectionDetails;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;

// The service listens on a port chosen at start-up, so suites of several services can run at the same time
// (ADR-0016). A subclass passes it in from @LocalServerPort, with the Kafka container's connection. ledger-service
// calls no vendor and no other service, so there is nothing to stub: a test publishes Posting requests to Kafka,
// reads results from Kafka, and reads the Ledger through ledger-service-client.
@SpringBootTest(webEnvironment = RANDOM_PORT)
@ActiveProfiles("test")
@DirtiesContext
@Import(TestcontainersConfiguration.class)
public abstract class BusinessTest {

  protected final String serviceUrl;
  protected final LedgerServiceClient client;
  protected final KafkaTestClient kafka;

  // The service's own client, built as the auto-configuration builds it, on the port of this run.
  protected BusinessTest(int port, KafkaConnectionDetails kafkaConnection) {
    this.serviceUrl = "http://localhost:" + port;
    this.client = new DefaultLedgerServiceClient(DefaultLedgerServiceClient.feignClient(serviceUrl,
      LedgerServiceClientAutoConfiguration.CONNECT_TIMEOUT, LedgerServiceClientAutoConfiguration.READ_TIMEOUT));
    this.kafka = new KafkaTestClient(String.join(",", kafkaConnection.getBootstrapServers()),
      JsonMapper.builder().build());
  }

  @AfterEach
  void closeKafka() {
    kafka.close();
  }
}
