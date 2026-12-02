package com.cryptoswap.venue.application.stream;

import static org.assertj.core.api.Assertions.assertThat;

import com.cryptoswap.venue.api.model.VenueTopics;
import com.cryptoswap.venue.test.FullContextIntegrationTest;
import com.cryptoswap.venue.test.utility.KafkaTestClient;
import tools.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.utils.Utils;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.env.Environment;
import org.springframework.test.context.TestPropertySource;

// The binder writes a dead letter to the partition its key selects, not the one it was read from, so
// one Exchange's dead letters stay in order whatever the partitions (MessagingConfiguration). The
// consumed topics, and so their dead-letter topics, have two partitions here, so the two can be told
// apart.
@TestPropertySource(properties = "spring.cloud.stream.kafka.binder.min-partition-count="
  + DeadLetterPartitionIntegrationTest.PARTITIONS)
class DeadLetterPartitionIntegrationTest extends FullContextIntegrationTest {

  static final int PARTITIONS = 2;

  private static final String COMMANDS = "test-" + VenueTopics.PLACE_ORDER_COMMANDS;
  private static final String DEAD_LETTERS = "test-" + VenueTopics.PLACE_ORDER_COMMANDS_DLQ;
  private static final Duration WAIT = Duration.ofSeconds(30);

  private final KafkaTestClient kafka;

  @Autowired
  DeadLetterPartitionIntegrationTest(ObjectMapper objectMapper, Environment environment) {
    super(objectMapper);
    this.kafka = new KafkaTestClient(
      Objects.requireNonNull(environment.getProperty("spring.cloud.stream.kafka.binder.brokers")), objectMapper);
  }

  @Test
  void shouldDeadLetterToThePartitionOfTheKeyNotOfTheRequest() {
    // given
    var key = UUID.randomUUID().toString();
    var keyPartition = partitionOf(key);
    var otherPartition = (keyPartition + 1) % PARTITIONS;

    // when
    kafka.sendRaw(COMMANDS, otherPartition, key, "not json");

    // then
    assertThat(deadLettersFor(key)).singleElement()
      .extracting(ConsumerRecord::partition, ConsumerRecord::value)
      .containsExactly(keyPartition, "not json");
  }

  private List<ConsumerRecord<String, String>> deadLettersFor(String key) {
    return kafka.recordsUntil(DEAD_LETTERS, WAIT, found -> found.stream().anyMatch(r -> key.equals(r.key())))
      .stream().filter(record -> key.equals(record.key())).toList();
  }

  // The partition Kafka's default partitioner gives the key.
  private static int partitionOf(String key) {
    return Utils.toPositive(Utils.murmur2(key.getBytes(StandardCharsets.UTF_8))) % PARTITIONS;
  }
}
