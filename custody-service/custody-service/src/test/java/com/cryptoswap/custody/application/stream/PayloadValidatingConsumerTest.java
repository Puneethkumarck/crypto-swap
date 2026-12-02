package com.cryptoswap.custody.application.stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cryptoswap.custody.domain.common.model.Asset;
import com.cryptoswap.custody.domain.exceptions.WalletResponseException;
import com.cryptoswap.custody.domain.exceptions.WalletServerException;
import java.util.ArrayList;
import java.util.List;
import jakarta.validation.Validation;
import jakarta.validation.constraints.NotBlank;
import org.junit.jupiter.api.Test;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.transaction.CannotCreateTransactionException;

class PayloadValidatingConsumerTest {

  record Payload(@NotBlank String name) {
  }

  private static final class RecordingConsumer extends PayloadValidatingConsumer<Payload> {

    private final List<Payload> processed = new ArrayList<>();
    private final RuntimeException failure;

    RecordingConsumer(RuntimeException failure) {
      super(Validation.buildDefaultValidatorFactory().getValidator());
      this.failure = failure;
    }

    @Override
    protected void processValid(Payload payload) {
      processed.add(payload);
      if (failure != null) {
        throw failure;
      }
    }
  }

  @Test
  void shouldProcessAValidPayload() {
    // given
    var consumer = new RecordingConsumer(null);

    // when
    consumer.accept(new Payload("watch"));

    // then
    assertThat(consumer.processed).containsExactly(new Payload("watch"));
  }

  @Test
  void shouldRefuseAnInvalidPayloadForGoodWithoutProcessingIt() {
    // given
    var consumer = new RecordingConsumer(null);

    // when / then
    assertThatThrownBy(() -> consumer.accept(new Payload(" ")))
      .isInstanceOf(NonRetryableMessageException.class)
      .hasMessage("Invalid Payload: name must not be blank");
    assertThat(consumer.processed).isEmpty();
  }

  @Test
  void shouldRethrowARetryableFailure() {
    // given
    var failure = WalletServerException.whileIssuingAddress(Asset.ETH, new IllegalStateException());
    var consumer = new RecordingConsumer(failure);

    // when / then
    assertThatThrownBy(() -> consumer.accept(new Payload("watch"))).isSameAs(failure);
  }

  // ADR-0019: a vendor answer we cannot use is unavailable, so the request is tried again.
  @Test
  void shouldRethrowAnAnswerTheVendorSentThatCannotBeUsed() {
    // given
    var failure = WalletResponseException.unexpectedResponse("no isValid for ETH");
    var consumer = new RecordingConsumer(failure);

    // when / then
    assertThatThrownBy(() -> consumer.accept(new Payload("watch"))).isSameAs(failure);
  }

  @Test
  void shouldRethrowALostOptimisticLock() {
    // given
    var failure = new OptimisticLockingFailureException("changed meanwhile");
    var consumer = new RecordingConsumer(failure);

    // when / then
    assertThatThrownBy(() -> consumer.accept(new Payload("watch"))).isSameAs(failure);
  }

  @Test
  void shouldRethrowADatabaseThatCannotBeReached() {
    // given
    var failure = new CannotCreateTransactionException("no connection");
    var consumer = new RecordingConsumer(failure);

    // when / then
    assertThatThrownBy(() -> consumer.accept(new Payload("watch"))).isSameAs(failure);
  }

  @Test
  void shouldRethrowATransientDatabaseFault() {
    // given
    var failure = new QueryTimeoutException("lock wait timeout");
    var consumer = new RecordingConsumer(failure);

    // when / then
    assertThatThrownBy(() -> consumer.accept(new Payload("watch"))).isSameAs(failure);
  }

  @Test
  void shouldRefuseAnyOtherFailureForGood() {
    // given
    var failure = new IllegalArgumentException("reference reused");
    var consumer = new RecordingConsumer(failure);

    // when / then
    assertThatThrownBy(() -> consumer.accept(new Payload("watch")))
      .isInstanceOf(NonRetryableMessageException.class)
      .hasMessage("reference reused")
      .hasCause(failure);
  }
}
