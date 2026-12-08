package com.cryptoswap.ledger.api.model;

import java.util.List;

public record PostingPageResponse(List<PostingResponse> items, int page, int size, long totalItems) {
}
