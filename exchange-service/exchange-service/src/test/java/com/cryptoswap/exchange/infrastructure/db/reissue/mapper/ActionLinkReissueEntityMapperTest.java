package com.cryptoswap.exchange.infrastructure.db.reissue.mapper;

import static com.cryptoswap.exchange.test.fixtures.ReissueFixtures.SOME_REISSUED_EXCHANGE_ID;
import static com.cryptoswap.exchange.test.fixtures.ReissueFixtures.orderedReissue;
import static com.cryptoswap.exchange.test.fixtures.ReissueFixtures.sentReissue;
import static org.assertj.core.api.Assertions.assertThat;

import com.cryptoswap.exchange.domain.notice.model.core.NoticeOutcome;
import com.cryptoswap.exchange.infrastructure.db.reissue.ActionLinkReissueKey;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;

// A reissue and its row (#43).
class ActionLinkReissueEntityMapperTest {

  private final ActionLinkReissueEntityMapper mapper = Mappers.getMapper(ActionLinkReissueEntityMapper.class);

  @Test
  void shouldReadBackAnOrder() {
    // given
    var ordered = orderedReissue(SOME_REISSUED_EXCHANGE_ID);

    // when
    var actual = mapper.toDomain(mapper.toEntity(ordered));

    // then
    assertThat(actual).isEqualTo(ordered);
  }

  @Test
  void shouldReadBackASentReissue() {
    // given
    var sent = sentReissue(SOME_REISSUED_EXCHANGE_ID);

    // when
    var actual = mapper.toDomain(mapper.toEntity(sent));

    // then
    assertThat(actual).isEqualTo(sent);
  }

  @Test
  void shouldKeyTheRowByTheExchangeAndTheKeyAndStoreTheOutcomeByName() {
    // when
    var actual = mapper.toEntity(sentReissue(SOME_REISSUED_EXCHANGE_ID));

    // then
    assertThat(new Object[]{actual.getKey(), actual.getOutcome()}).containsExactly(
      new ActionLinkReissueKey(SOME_REISSUED_EXCHANGE_ID, "ops-link-1"), NoticeOutcome.SENT);
  }
}
