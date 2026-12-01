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

// The outbox counts a result as sent only once the broker has it: the Kafka binder, which lives in its own child
// context, sends to the result topic synchronously.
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
