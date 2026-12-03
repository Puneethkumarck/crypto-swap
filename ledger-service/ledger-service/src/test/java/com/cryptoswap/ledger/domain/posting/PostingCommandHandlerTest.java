package com.cryptoswap.ledger.domain.posting;

import static com.cryptoswap.ledger.test.fixtures.PostingFixtures.SOME_TIME;
import static com.cryptoswap.ledger.test.fixtures.PostingFixtures.credit;
import static com.cryptoswap.ledger.test.fixtures.PostingFixtures.debit;
import static com.cryptoswap.ledger.test.fixtures.PostingFixtures.postingRequestBuilder;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.never;

import com.cryptoswap.ledger.domain.EventPublisher;
import com.cryptoswap.ledger.domain.common.model.Asset;
import com.cryptoswap.ledger.domain.exceptions.ReferenceReusedException;
import com.cryptoswap.ledger.domain.posting.model.core.Account;
import com.cryptoswap.ledger.domain.posting.model.core.Posting;
import com.cryptoswap.ledger.domain.posting.model.core.PostingOutcome;
import com.cryptoswap.ledger.domain.posting.model.core.PostingRefusal;
import com.cryptoswap.ledger.domain.posting.model.core.PostingResult;
import com.cryptoswap.ledger.domain.posting.model.core.RefusalReason;
import java.time.Clock;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class PostingCommandHandlerTest {

  @Mock
  private PostingRepository postingRepository;
  @Mock
  private PostingRefusalRepository refusalRepository;
  @Mock
  private EventPublisher<PostingResult> eventPublisher;

  private PostingCommandHandler handler;

  @BeforeEach
  void setUp() {
    handler = new PostingCommandHandler(postingRepository, refusalRepository, eventPublisher,
      Clock.fixed(SOME_TIME, ZoneOffset.UTC));
  }

  @Test
  void shouldPostABalancedRequestAndReportIt() {
    // given
    var request = postingRequestBuilder().build();
    given(postingRepository.findByReference(request.reference())).willReturn(Optional.empty());
    given(refusalRepository.findByReference(request.reference())).willReturn(Optional.empty());
    given(postingRepository.save(any())).willAnswer(invocation -> invocation.getArgument(0));

    // when
    handler.handle(request);

    // then
    var saved = ArgumentCaptor.forClass(Posting.class);
    then(postingRepository).should().save(saved.capture());
    assertThat(saved.getValue()).usingRecursiveComparison().ignoringFields("id", "publicId")
      .isEqualTo(Posting.createNew(request, SOME_TIME));
    then(eventPublisher).should().publish(PostingResult.posted(saved.getValue()));
    then(refusalRepository).should(never()).save(any());
  }

  @Test
  void shouldRecordAnUnbalancedRequestAsRefusedAndReportIt() {
    // given
    var request = postingRequestBuilder().entries(List.of(
      debit(Account.CUSTODY, Asset.BTC, "0.5"), credit(Account.OWED_TO_GUESTS, Asset.BTC, "0.4"))).build();
    given(postingRepository.findByReference(request.reference())).willReturn(Optional.empty());
    given(refusalRepository.findByReference(request.reference())).willReturn(Optional.empty());
    given(refusalRepository.save(any())).willAnswer(invocation -> invocation.getArgument(0));

    // when
    handler.handle(request);

    // then
    var saved = ArgumentCaptor.forClass(PostingRefusal.class);
    then(refusalRepository).should().save(saved.capture());
    assertThat(saved.getValue()).usingRecursiveComparison().ignoringFields("id")
      .isEqualTo(PostingRefusal.createNew(request, RefusalReason.UNBALANCED, SOME_TIME));
    var published = ArgumentCaptor.forClass(PostingResult.class);
    then(eventPublisher).should().publish(published.capture());
    assertThat(published.getValue()).isEqualTo(new PostingResult(request.exchangeId(), null, request.reference(),
      PostingOutcome.REFUSED, null, RefusalReason.UNBALANCED));
    then(postingRepository).should(never()).save(any());
  }

  @Test
  void shouldRefuseAnAmountWithTooManyDecimals() {
    // given
    var request = postingRequestBuilder().entries(List.of(
      debit(Account.CUSTODY, Asset.USDT, "1.0000001"), credit(Account.OWED_TO_GUESTS, Asset.USDT, "1.0000001")))
      .build();
    given(postingRepository.findByReference(request.reference())).willReturn(Optional.empty());
    given(refusalRepository.findByReference(request.reference())).willReturn(Optional.empty());
    given(refusalRepository.save(any())).willAnswer(invocation -> invocation.getArgument(0));

    // when
    handler.handle(request);

    // then
    var published = ArgumentCaptor.forClass(PostingResult.class);
    then(eventPublisher).should().publish(published.capture());
    assertThat(published.getValue().refusalReason()).isEqualTo(RefusalReason.AMOUNT_EXCEEDS_ASSET_DECIMALS);
  }

  @Test
  void shouldIgnoreARedeliveryOfAPostedRequest() {
    // given
    var request = postingRequestBuilder().build();
    given(postingRepository.findByReference(request.reference()))
      .willReturn(Optional.of(Posting.createNew(request, SOME_TIME)));

    // when
    handler.handle(request);

    // then
    then(postingRepository).should(never()).save(any());
    then(refusalRepository).should(never()).save(any());
    then(eventPublisher).should(never()).publish(any());
  }

  @Test
  void shouldIgnoreARedeliveryOfARefusedRequest() {
    // given
    var request = postingRequestBuilder().entries(List.of(
      debit(Account.CUSTODY, Asset.BTC, "0.5"), credit(Account.OWED_TO_GUESTS, Asset.BTC, "0.4"))).build();
    given(postingRepository.findByReference(request.reference())).willReturn(Optional.empty());
    given(refusalRepository.findByReference(request.reference()))
      .willReturn(Optional.of(PostingRefusal.createNew(request, RefusalReason.UNBALANCED, SOME_TIME)));

    // when
    handler.handle(request);

    // then
    then(postingRepository).should(never()).save(any());
    then(refusalRepository).should(never()).save(any());
    then(eventPublisher).should(never()).publish(any());
  }

  @Test
  void shouldRefuseAReferenceReusedForADifferentPosting() {
    // given
    var posted = postingRequestBuilder().build();
    var request = postingRequestBuilder().entries(List.of(
      debit(Account.CUSTODY, Asset.BTC, "0.6"), credit(Account.OWED_TO_GUESTS, Asset.BTC, "0.6"))).build();
    given(postingRepository.findByReference(request.reference()))
      .willReturn(Optional.of(Posting.createNew(posted, SOME_TIME)));

    // when / then
    assertThatThrownBy(() -> handler.handle(request))
      .isInstanceOf(ReferenceReusedException.class)
      .hasMessage("Reference %s was already used by a different Posting request".formatted(request.reference()));
    then(eventPublisher).should(never()).publish(any());
  }

  @Test
  void shouldRefuseAReferenceReusedAfterARefusal() {
    // given
    var refused = postingRequestBuilder().entries(List.of(
      debit(Account.CUSTODY, Asset.BTC, "0.5"), credit(Account.OWED_TO_GUESTS, Asset.BTC, "0.4"))).build();
    var request = postingRequestBuilder().build();
    given(postingRepository.findByReference(request.reference())).willReturn(Optional.empty());
    given(refusalRepository.findByReference(request.reference()))
      .willReturn(Optional.of(PostingRefusal.createNew(refused, RefusalReason.UNBALANCED, SOME_TIME)));

    // when / then
    assertThatThrownBy(() -> handler.handle(request)).isInstanceOf(ReferenceReusedException.class);
    then(postingRepository).should(never()).save(any());
    then(eventPublisher).should(never()).publish(any());
  }
}
