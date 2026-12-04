package com.cryptoswap.ledger.application.stream.posting;

import static com.cryptoswap.ledger.api.model.PostingFixtures.postingRequestedEventBuilder;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cryptoswap.ledger.application.stream.NonRetryableMessageException;
import com.cryptoswap.ledger.application.stream.posting.mapper.PostingRequestMapperImpl;
import com.cryptoswap.ledger.domain.EventHandler;
import com.cryptoswap.ledger.domain.common.model.Asset;
import com.cryptoswap.ledger.domain.exceptions.ReferenceReusedException;
import com.cryptoswap.ledger.domain.posting.model.core.Account;
import com.cryptoswap.ledger.domain.posting.model.core.PostingRequest;
import com.cryptoswap.ledger.domain.posting.model.core.RequestedEntry;
import com.cryptoswap.ledger.domain.posting.model.core.Side;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import jakarta.validation.Validation;
import org.junit.jupiter.api.Test;

class PostingRequestedConsumerTest {

  private final List<PostingRequest> handled = new ArrayList<>();

  @Test
  void shouldHandTheRequestToTheDomainAsItWasSent() {
    // given
    var event = postingRequestedEventBuilder().build();
    var consumer = consumer(handled::add);

    // when
    consumer.accept(event);

    // then
    assertThat(handled).containsExactly(new PostingRequest(event.exchangeId(), null, event.reference(),
      "Deposit received", List.of(
        new RequestedEntry(Account.CUSTODY, Side.DEBIT, Asset.BTC, new BigDecimal("0.5")),
        new RequestedEntry(Account.OWED_TO_GUESTS, Side.CREDIT, Asset.BTC, new BigDecimal("0.5")))));
  }

  @Test
  void shouldDeadLetterAReusedReference() {
    // given
    var consumer = consumer(request -> {
      throw ReferenceReusedException.of(request.reference());
    });

    // when / then
    assertThatThrownBy(() -> consumer.accept(postingRequestedEventBuilder().build()))
      .isInstanceOf(NonRetryableMessageException.class)
      .hasCauseInstanceOf(ReferenceReusedException.class);
  }

  private static PostingRequestedConsumer consumer(EventHandler<PostingRequest> handler) {
    return new PostingRequestedConsumer(Validation.buildDefaultValidatorFactory().getValidator(), handler,
      new PostingRequestMapperImpl());
  }
}
