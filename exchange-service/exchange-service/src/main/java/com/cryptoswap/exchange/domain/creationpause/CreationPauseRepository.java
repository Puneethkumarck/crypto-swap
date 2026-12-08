package com.cryptoswap.exchange.domain.creationpause;

import com.cryptoswap.exchange.domain.creationpause.model.CreationPausePage;
import com.cryptoswap.exchange.domain.creationpause.model.core.CreationPause;
import com.cryptoswap.exchange.domain.creationpause.model.core.CreationScope;
import com.cryptoswap.exchange.domain.creationpause.model.query.ListCreationPausesQuery;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface CreationPauseRepository {

  Optional<CreationPause> findByScope(CreationScope scope);

  List<CreationPause> findByScopes(Collection<CreationScope> scopes);

  CreationPausePage findPaused(ListCreationPausesQuery query);

  CreationPause save(CreationPause pause);
}
