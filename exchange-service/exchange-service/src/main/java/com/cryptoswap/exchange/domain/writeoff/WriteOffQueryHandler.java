package com.cryptoswap.exchange.domain.writeoff;

import com.cryptoswap.exchange.domain.writeoff.model.WriteOffPage;
import com.cryptoswap.exchange.domain.writeoff.model.query.ListWriteOffsQuery;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class WriteOffQueryHandler {

  private final WriteOffRepository writeOffs;

  @Transactional(readOnly = true)
  public WriteOffPage list(ListWriteOffsQuery query) {
    return writeOffs.findAll(query);
  }
}
