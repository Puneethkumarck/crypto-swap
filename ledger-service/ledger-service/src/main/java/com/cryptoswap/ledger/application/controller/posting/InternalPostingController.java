package com.cryptoswap.ledger.application.controller.posting;

import com.cryptoswap.ledger.api.model.PostingPageResponse;
import com.cryptoswap.ledger.application.controller.mapper.LedgerResponseMapper;
import com.cryptoswap.ledger.domain.posting.PostingQueryHandler;
import lombok.RequiredArgsConstructor;
import java.util.UUID;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

// Internal routes are admitted by the private network (ADR-0017).
@RestController
@RequestMapping("/internal/v1/exchanges/{exchangeId}/postings")
@RequiredArgsConstructor
class InternalPostingController {

  static final int MAX_PAGE_SIZE = 100;

  private final PostingQueryHandler queryHandler;
  private final LedgerResponseMapper mapper;

  @GetMapping
  PostingPageResponse findPostingsOfExchange(@PathVariable UUID exchangeId,
    @RequestParam(defaultValue = "0") @Min(0) int page,
    @RequestParam(defaultValue = "20") @Min(1) @Max(MAX_PAGE_SIZE) int size) {
    return mapper.toResponse(queryHandler.findPostingsOfExchange(exchangeId, page, size));
  }
}
