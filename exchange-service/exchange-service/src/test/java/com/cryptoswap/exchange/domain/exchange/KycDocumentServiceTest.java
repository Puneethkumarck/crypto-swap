package com.cryptoswap.exchange.domain.exchange;

import static com.cryptoswap.exchange.test.TestUtils.argThatIsEqualIgnoringTimestampsAnd;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.exchange.test.fixtures.OperatorActionFixtures.SOME_ACTION_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.ALICE_USER;
import static com.cryptoswap.exchange.test.fixtures.ScreeningFixtures.heldExchange;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.BDDMockito.willThrow;

import com.cryptoswap.exchange.domain.exceptions.DependencyRefusedException;
import com.cryptoswap.exchange.domain.exceptions.ExchangeNotFoundException;
import com.cryptoswap.exchange.domain.exchange.model.core.KycDocumentLink;
import com.cryptoswap.exchange.domain.exchange.model.core.KycDocumentOrder;
import com.cryptoswap.exchange.domain.operatoraction.OperatorActionRepository;
import com.cryptoswap.exchange.domain.operatoraction.model.core.OperatorAction;
import com.cryptoswap.exchange.domain.operatoraction.model.core.OperatorActionSubject;
import com.cryptoswap.exchange.domain.operatoraction.model.core.OperatorActionType;
import com.cryptoswap.exchange.domain.operatoraction.model.core.SubjectType;
import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.Mockito;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class KycDocumentServiceTest {

  private static final KycDocumentOrder SOME_KYC_ORDER = new KycDocumentOrder("kyc-1", "kyc/passport-1.pdf",
    "Passport sent to support");
  private static final KycDocumentLink SOME_KYC_LINK = new KycDocumentLink(SOME_EXCHANGE_ID, "kyc/passport-1.pdf",
    "ops-alice", Instant.parse("2026-12-08T10:00:00Z"));

  @Mock
  private ExchangeRepository exchanges;
  @Mock
  private ComplianceReviewRecorder complianceReviews;
  @Mock
  private OperatorActionRepository actions;

  private KycDocumentService service;

  @BeforeEach
  void createService() {
    service = new KycDocumentService(exchanges, complianceReviews, actions, SOME_ACTION_CLOCK);
  }

  @Test
  void shouldLinkTheDocumentInComplianceServiceThenRecordTheAction() {
    // given
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(heldExchange()));
    given(complianceReviews.linkKycDocument(SOME_EXCHANGE_ID, "kyc-1", "kyc/passport-1.pdf", ALICE_USER))
      .willReturn(SOME_KYC_LINK);

    // when
    var actual = service.link(SOME_EXCHANGE_ID, SOME_KYC_ORDER, ALICE_USER);

    // then
    assertThat(actual).isEqualTo(SOME_KYC_LINK);
    InOrder inOrder = Mockito.inOrder(complianceReviews, actions);
    then(complianceReviews).should(inOrder).linkKycDocument(SOME_EXCHANGE_ID, "kyc-1", "kyc/passport-1.pdf",
      ALICE_USER);
    then(actions).should(inOrder).recordOnce(argThatIsEqualIgnoringTimestampsAnd(OperatorAction.keyed(ALICE_USER,
      OperatorActionType.LINK_KYC_DOCUMENT, new OperatorActionSubject(SubjectType.EXCHANGE,
        SOME_EXCHANGE_ID.toString()),
      "Passport sent to support", "kyc-1", SOME_ACTION_CLOCK), "id", "publicId"));
  }

  @Test
  void shouldRecordNothingWhenComplianceServiceRefusesTheLink() {
    // given
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(heldExchange()));
    willThrow(DependencyRefusedException.refused("compliance-service", 404, "CSW-CMP-0003",
      new IllegalStateException("refused")))
      .given(complianceReviews).linkKycDocument(SOME_EXCHANGE_ID, "kyc-1", "kyc/passport-1.pdf", ALICE_USER);

    // when / then
    assertThatThrownBy(() -> service.link(SOME_EXCHANGE_ID, SOME_KYC_ORDER, ALICE_USER))
      .isInstanceOf(DependencyRefusedException.class);
    then(actions).shouldHaveNoInteractions();
  }

  @Test
  void shouldRefuseAnExchangeNoOneHas() {
    // given
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.empty());

    // when / then
    assertThatThrownBy(() -> service.link(SOME_EXCHANGE_ID, SOME_KYC_ORDER, ALICE_USER))
      .isInstanceOf(ExchangeNotFoundException.class);
    then(complianceReviews).shouldHaveNoInteractions();
    then(actions).shouldHaveNoInteractions();
  }
}
