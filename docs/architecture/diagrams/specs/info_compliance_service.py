from svgkit import Tables

d = Tables("compliance-service · data",
           "Four write-once records. No foreign keys: the tables meet by the Exchange ID and screening references.",
           ncols=2)

RESULT = ("result", "CLEAR | FLAGGED | UNAVAILABLE", "")
DECISION = ("decision", "PROCEED | HOLD | REFUSE", "")

d.table("DEPOSIT_SCREENING", "c", [
    ("id", "string", "PK"), ("public_id", "string", "UK"), ("exchange_id", "string · Exchange ID", ""),
    ("reference", "string · idempotency reference", "UK"), ("asset", "string", ""),
    ("deposit_address", "string", ""), ("transaction_hash", "string", ""), ("amount", "decimal", ""),
    RESULT, DECISION, ("screened_at", "datetime", ""),
], note="One screening of a deposit, one per reference. Its reference is the deposit_reference of zero or "
        "more REVIEW_DECISION rows, and it shares the exchange_id of ADDRESS_SCREENING rows; no FK.", col=0)
d.table("ADDRESS_SCREENING", "c", [
    ("id", "string", "PK"), ("public_id", "string", "UK"),
    ("exchange_id", "string? · Exchange ID, nullable since V6", ""),
    ("unassigned_deposit_id", "string? · V6", ""),
    ("reference", "string? · V5, indexed, not unique", ""), ("asset", "string", ""),
    ("address", "string · binary collation", ""), RESULT, DECISION, ("screened_at", "datetime", ""),
], note="One screening of an address. Exactly one subject is set: exchange_id or unassigned_deposit_id. "
        "Same exchange_id as DEPOSIT_SCREENING, no FK.", col=0)
d.table("REVIEW_DECISION", "x", [
    ("id", "string", "PK"), ("public_id", "string", "UK"),
    ("exchange_id", "string · with idempotency_key", "UK"),
    ("idempotency_key", "string · operator's key", "UK"),
    ("outcome", "RELEASE | REFUND | KEEP", ""),
    ("deposit_reference", "string · V4", ""), ("operator", "string", ""), ("decided_at", "datetime", ""),
], note="An operator's decision on a held deposit. deposit_reference is the screening reference of the deposit "
        "decided: a DEPOSIT_SCREENING reference, no FK. Same exchange_id as KYC_DOCUMENT rows, no FK.", col=1)
d.table("KYC_DOCUMENT", "x", [
    ("id", "string", "PK"), ("public_id", "string", "UK"),
    ("exchange_id", "string · with idempotency_key", "UK"),
    ("idempotency_key", "string", "UK"),
    ("document_reference", "string · where it is kept", ""), ("operator", "string", ""),
    ("linked_at", "datetime", ""),
], note="A KYC document an operator linked: only a reference to where it is kept. Same exchange_id as "
        "REVIEW_DECISION rows, no FK.", col=1)
