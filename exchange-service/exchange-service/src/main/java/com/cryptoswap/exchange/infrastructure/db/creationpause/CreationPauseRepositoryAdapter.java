package com.cryptoswap.exchange.infrastructure.db.creationpause;

import com.cryptoswap.exchange.domain.creationpause.CreationPauseRepository;
import com.cryptoswap.exchange.domain.creationpause.model.CreationPausePage;
import com.cryptoswap.exchange.domain.creationpause.model.core.CreationPause;
import com.cryptoswap.exchange.domain.creationpause.model.core.CreationScope;
import com.cryptoswap.exchange.domain.creationpause.model.query.ListCreationPausesQuery;
import com.cryptoswap.exchange.domain.exceptions.ConcurrentChangeException;
import com.cryptoswap.exchange.infrastructure.db.creationpause.mapper.CreationPauseEntityMapper;
import lombok.RequiredArgsConstructor;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class CreationPauseRepositoryAdapter implements CreationPauseRepository {

  static final String SCOPE_CONSTRAINT = "uq_exchange_creation_pause_scope";

  private final CreationPauseJpaRepository pauses;
  private final CreationPauseViewJpaRepository paused;
  private final CreationPauseEntityMapper mapper;

  @Override
  public Optional<CreationPause> findByScope(CreationScope scope) {
    return pauses.findByScope(scope.reference()).map(mapper::toDomain);
  }

  @Override
  public List<CreationPause> findByScopes(Collection<CreationScope> scopes) {
    return pauses.findByScopeIn(scopes.stream().map(CreationScope::reference).toList()).stream()
      .map(mapper::toDomain)
      .toList();
  }

  @Override
  public CreationPausePage findPaused(ListCreationPausesQuery query) {
    var page = paused.findAllByOrderByScopeOrderAscScopeAsc(PageRequest.of(query.page(), query.size()));
    return new CreationPausePage(page.getContent().stream().map(mapper::toPausedCreation).toList(), query.page(),
      query.size(), page.getTotalElements());
  }

  // Two operators changing one scope at once: the first change is kept, and the other meets either the
  // version it read gone stale or, for two first pauses, the scope's unique key.
  @Override
  public CreationPause save(CreationPause pause) {
    try {
      return mapper.toDomain(pauses.saveAndFlush(mapper.toEntity(pause)));
    } catch (OptimisticLockingFailureException e) {
      throw ConcurrentChangeException.ofCreationPause(pause.scope().reference(), e);
    } catch (DataIntegrityViolationException e) {
      if (violatesScope(e)) {
        throw ConcurrentChangeException.ofCreationPause(pause.scope().reference(), e);
      }
      throw e;
    }
  }

  // MySQL may prefix the constraint's name with the table's.
  private static boolean violatesScope(DataIntegrityViolationException e) {
    return e.getCause() instanceof ConstraintViolationException violation
      && violation.getKind() == ConstraintViolationException.ConstraintKind.UNIQUE
      && violation.getConstraintName() != null
      && violation.getConstraintName().toLowerCase(Locale.ROOT).endsWith(SCOPE_CONSTRAINT);
  }
}
