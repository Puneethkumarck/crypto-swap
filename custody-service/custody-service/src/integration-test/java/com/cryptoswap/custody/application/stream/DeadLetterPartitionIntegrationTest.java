package com.cryptoswap.custody.application.stream;

import static org.assertj.core.api.Assertions.assertThat;

import com.cryptoswap.custody.api.model.CustodyTopics;
import com.cryptoswap.custody.test.FullContextIntegrationTest;
import com.cryptoswap.custody.test.KafkaTopicReader;
import com.cryptoswap.custody.test.KafkaTopicWriter;
import tools.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.utils.Utils;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.kafka.autoconfigure.KafkaConnectionDetails;
import org.springframework.test.context.TestPropertySource;

@TestPropertySource(properties = "spring.cloud.stream.kafka.binder.min-partition-count="
  + DeadLetterPartitionIntegrationTest.PARTITIONS)
class DeadLetterPartitionIntegrationTest extends FullContextIntegrationTest {

  static final int PARTITIONS = 2;

  private static final Duration WAIT = Duration.ofSeconds(30);

  private final KafkaTopicWriter commands;
  private final String bootstrapServers;
  private KafkaTopicReader deadLetters;

  @Autowired
  DeadLetterPartitionIntegrationTest(ObjectMapper objectMapper, KafkaConnectionDetails kafka) {
    super(objectMapper);
    this.bootstrapServers = String.join(",", kafka.getBootstrapServers());
    this.commands = new KafkaTopicWriter(bootstrapServers, objectMapper);
  }

  @BeforeEach
  void openReader() {
    deadLetters = new KafkaTopicReader(bootstrapServers,
      CustodyTopics.TRANSFER_REQUESTS + CustodyTopics.DEAD_LETTER_SUFFIX);
  }

  @AfterEach
  void closeReader() {
    deadLetters.close();
  }

  @Test
  void shouldDeadLetterToThePartitionOfTheKeyNotOfTheRequest() {
    // given
    var key = UUID.randomUUID().toString();
    var keyPartition = partitionOf(key);
    var otherPartition = (keyPartition + 1) % PARTITIONS;

    // when
    commands.sendRaw(CustodyTopics.TRANSFER_REQUESTS, otherPartition, key, "not json");

    // then
    assertThat(deadLettersFor(key)).singleElement()
      .extracting(ConsumerRecord::partition, ConsumerRecord::value)
      .containsExactly(keyPartition, "not json");
  }

  private List<ConsumerRecord<String, String>> deadLettersFor(String key) {
    return deadLetters.read(1, WAIT).stream().filter(record -> key.equals(record.key())).toList();
  }

  private static int partitionOf(String key) {
    return Utils.toPositive(Utils.murmur2(key.getBytes(StandardCharsets.UTF_8))) % PARTITIONS;
  }
}
