package com.cryptoswap.compliance.domain.screening.model.query;

import com.cryptoswap.compliance.domain.review.model.core.KycDocumentLink;
import com.cryptoswap.compliance.domain.review.model.core.ReviewDecision;
import com.cryptoswap.compliance.domain.screening.model.core.AddressScreening;
import com.cryptoswap.compliance.domain.screening.model.core.DepositScreening;
import java.util.List;
import java.util.UUID;

// Everything on record for one Exchange, each list oldest first.
public record ComplianceRecord(UUID exchangeId, List<AddressScreening> recipientAddressScreenings,
  List<DepositScreening> depositScreenings, List<ReviewDecision> reviewDecisions,
  List<KycDocumentLink> kycDocuments) {

  public ComplianceRecord {
    recipientAddressScreenings = List.copyOf(recipientAddressScreenings);
    depositScreenings = List.copyOf(depositScreenings);
    reviewDecisions = List.copyOf(reviewDecisions);
    kycDocuments = List.copyOf(kycDocuments);
  }
}
