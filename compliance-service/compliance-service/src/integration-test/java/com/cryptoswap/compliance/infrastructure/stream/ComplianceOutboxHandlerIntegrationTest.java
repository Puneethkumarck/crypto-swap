package com.cryptoswap.compliance.infrastructure.stream;

import static org.assertj.core.api.Assertions.assertThat;

import com.cryptoswap.compliance.api.model.DepositScreeningDecision;
import com.cryptoswap.compliance.application.config.EventRouting;
import com.cryptoswap.compliance.test.FullContextIntegrationTest;
import tools.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cloud.stream.binder.BinderFactory;
import org.springframework.cloud.stream.binder.ExtendedPropertiesBinder;
import org.springframework.cloud.stream.binder.kafka.properties.KafkaConsumerProperties;
import org.springframework.cloud.stream.binder.kafka.properties.KafkaProducerProperties;
import org.springframework.messaging.MessageChannel;

class ComplianceOutboxHandlerIntegrationTest extends FullContextIntegrationTest {

  private final BinderFactory binderFactory;
  private final EventRouting routing;

  @Autowired
  ComplianceOutboxHandlerIntegrationTest(ObjectMapper objectMapper, BinderFactory binderFactory,
    EventRouting routing) {
    super(objectMapper);
    this.binderFactory = binderFactory;
    this.routing = routing;
  }

  @Test
  // The binder factory answers a raw binder, so the cast to Kafka's properties binder is unchecked.
  @SuppressWarnings("unchecked")
  void shouldWaitForTheBrokerBeforeCountingASendAsDone() {
    // given
    var binder = (ExtendedPropertiesBinder<MessageChannel, KafkaConsumerProperties, KafkaProducerProperties>) binderFactory
      .getBinder(null, MessageChannel.class);

    // when
    var producer = binder.getExtendedProducerProperties(
      routing.outputFor(DepositScreeningDecision.class).destination());

    // then
    assertThat(producer.isSync()).isTrue();
  }
}
