package com.cryptoswap.compliance.infrastructure.client.didit;

import com.fasterxml.jackson.annotation.JsonProperty;

// An inbound crypto deposit for Didit's transaction screening: the hash is screened as it reached our Deposit
// Address. Didit requires a subject name, and a Guest has none.
record DiditTransactionRequest(
  @JsonProperty("transaction_id") String transactionId,
  @JsonProperty("transaction_category") String transactionCategory,
  @JsonProperty("include_crypto_screening") boolean includeCryptoScreening,
  @JsonProperty("transaction_details") Details transactionDetails,
  Subject subject) {

  static final String GUEST = "Guest";

  record Details(
    String direction,
    String amount,
    String currency,
    @JsonProperty("currency_kind") String currencyKind,
    @JsonProperty("action_type") String actionType,
    @JsonProperty("payment_reference_id") String paymentReferenceId,
    @JsonProperty("crypto_params") CryptoParams cryptoParams) {
  }

  record CryptoParams(@JsonProperty("crypto_chain") String cryptoChain) {
  }

  record Subject(
    @JsonProperty("entity_type") String entityType,
    @JsonProperty("vendor_data") String vendorData,
    @JsonProperty("full_name") String fullName,
    @JsonProperty("payment_method") PaymentMethod paymentMethod) {
  }

  record PaymentMethod(
    @JsonProperty("method_type") String methodType,
    @JsonProperty("account_id") String accountId) {
  }
}
