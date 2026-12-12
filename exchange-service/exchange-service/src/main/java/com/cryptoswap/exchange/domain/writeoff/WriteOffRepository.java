package com.cryptoswap.exchange.domain.writeoff;

import com.cryptoswap.exchange.domain.writeoff.model.WriteOffPage;
import com.cryptoswap.exchange.domain.writeoff.model.core.WriteOff;
import com.cryptoswap.exchange.domain.writeoff.model.query.ListWriteOffsQuery;
import java.util.Optional;
import java.util.UUID;

public interface WriteOffRepository {

  Optional<WriteOff> findByPublicId(UUID publicId);

  Optional<WriteOff> findByOrigin(String origin);

  Optional<WriteOff> getAndLock(UUID publicId);

  WriteOffPage findAll(ListWriteOffsQuery query);

  WriteOff save(WriteOff writeOff);
}
