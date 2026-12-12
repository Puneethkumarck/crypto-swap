package com.cryptoswap.exchange.infrastructure.db.writeoff;

import com.cryptoswap.exchange.domain.exceptions.ConcurrentChangeException;
import com.cryptoswap.exchange.domain.writeoff.WriteOffRepository;
import com.cryptoswap.exchange.domain.writeoff.model.WriteOffPage;
import com.cryptoswap.exchange.domain.writeoff.model.core.WriteOff;
import com.cryptoswap.exchange.domain.writeoff.model.query.ListWriteOffsQuery;
import com.cryptoswap.exchange.infrastructure.db.writeoff.mapper.WriteOffEntityMapper;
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
public class WriteOffRepositoryAdapter implements WriteOffRepository {

  static final String ORIGIN_CONSTRAINT = "uq_exchange_write_off_origin";

  private final WriteOffJpaRepository writeOffs;
  private final WriteOffViewJpaRepository rows;
  private final WriteOffEntityMapper mapper;

  @Override
  public Optional<WriteOff> findByPublicId(UUID publicId) {
    return writeOffs.findByPublicId(publicId).map(mapper::toDomain);
  }

  @Override
  public Optional<WriteOff> findByOrigin(String origin) {
    return writeOffs.findByOrigin(origin).map(mapper::toDomain);
  }

  @Override
  public Optional<WriteOff> getAndLock(UUID publicId) {
    return writeOffs.findForUpdateByPublicId(publicId).map(mapper::toDomain);
  }

  @Override
  public WriteOffPage findAll(ListWriteOffsQuery query) {
    var page = rows.findAllByOrderByCreatedAtDescIdDesc(PageRequest.of(query.page(), query.size()));
    return new WriteOffPage(page.getContent().stream().map(mapper::toSummary).toList(), query.page(), query.size(),
      page.getTotalElements());
  }

  @Override
  public WriteOff save(WriteOff writeOff) {
    try {
      return mapper.toDomain(writeOffs.saveAndFlush(mapper.toEntity(writeOff)));
    } catch (OptimisticLockingFailureException e) {
      throw ConcurrentChangeException.ofWriteOff(writeOff.publicId().toString(), e);
    } catch (DataIntegrityViolationException e) {
      if (violatesOrigin(e)) {
        throw ConcurrentChangeException.ofWriteOff(writeOff.origin(), e);
      }
      throw e;
    }
  }

  private static boolean violatesOrigin(DataIntegrityViolationException e) {
    return e.getCause() instanceof ConstraintViolationException violation
      && violation.getKind() == ConstraintViolationException.ConstraintKind.UNIQUE
      && violation.getConstraintName() != null
      && violation.getConstraintName().toLowerCase(Locale.ROOT).endsWith(ORIGIN_CONSTRAINT);
  }
}
