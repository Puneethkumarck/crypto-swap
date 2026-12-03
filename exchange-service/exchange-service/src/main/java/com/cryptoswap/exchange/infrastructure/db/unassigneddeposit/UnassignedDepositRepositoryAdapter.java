package com.cryptoswap.exchange.infrastructure.db.unassigneddeposit;

import com.cryptoswap.exchange.domain.exceptions.ConcurrentChangeException;
import com.cryptoswap.exchange.domain.unassigneddeposit.UnassignedDepositRepository;
import com.cryptoswap.exchange.domain.unassigneddeposit.model.UnassignedDepositPage;
import com.cryptoswap.exchange.domain.unassigneddeposit.model.core.UnassignedDeposit;
import com.cryptoswap.exchange.domain.unassigneddeposit.model.query.ListUnassignedDepositsQuery;
import com.cryptoswap.exchange.infrastructure.db.unassigneddeposit.mapper.UnassignedDepositEntityMapper;
import lombok.RequiredArgsConstructor;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class UnassignedDepositRepositoryAdapter implements UnassignedDepositRepository {

  static final String KEY_CONSTRAINT = "uq_exchange_unassigned_deposit_key";

  private final UnassignedDepositJpaRepository deposits;
  private final UnassignedDepositViewJpaRepository rows;
  private final UnassignedDepositEntityMapper mapper;

  @Override
  public Optional<UnassignedDeposit> findByPublicId(UUID publicId) {
    return deposits.findByPublicId(publicId).map(mapper::toDomain);
  }

  @Override
  public Optional<UnassignedDeposit> findByKey(String key) {
    return deposits.findByDepositKey(key).map(mapper::toDomain);
  }

  @Override
  public Optional<UnassignedDeposit> getAndLock(UUID publicId) {
    return deposits.findForUpdateByPublicId(publicId).map(mapper::toDomain);
  }

  @Override
  public UnassignedDepositPage findAll(ListUnassignedDepositsQuery query) {
    var page = rows.findAllByOrderByFirstSeenAtDescIdDesc(PageRequest.of(query.page(), query.size()));
    return new UnassignedDepositPage(page.getContent().stream().map(mapper::toSummary).toList(), query.page(),
      query.size(), page.getTotalElements());
  }

  // Two changes to one deposit at once: the first is kept, and the other meets either the version it read gone
  // stale or, for two first notifications, the deposit's unique key.
  @Override
  public UnassignedDeposit save(UnassignedDeposit deposit) {
    try {
      return mapper.toDomain(deposits.saveAndFlush(mapper.toEntity(deposit)));
    } catch (OptimisticLockingFailureException e) {
      throw ConcurrentChangeException.ofUnassignedDeposit(deposit.key(), e);
    } catch (DataIntegrityViolationException e) {
      if (violatesKey(e)) {
        throw ConcurrentChangeException.ofUnassignedDeposit(deposit.key(), e);
      }
      throw e;
    }
  }

  // MySQL may prefix the constraint's name with the table's.
  private static boolean violatesKey(DataIntegrityViolationException e) {
    return e.getCause() instanceof ConstraintViolationException violation
      && violation.getKind() == ConstraintViolationException.ConstraintKind.UNIQUE
      && violation.getConstraintName() != null
      && violation.getConstraintName().toLowerCase(Locale.ROOT).endsWith(KEY_CONSTRAINT);
  }
}
