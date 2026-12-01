package com.cryptoswap.ledger.api.model;

import java.util.List;

// One page of Postings, oldest first.
public record PostingPageResponse(List<PostingResponse> items, int page, int size, long totalItems) {
}
