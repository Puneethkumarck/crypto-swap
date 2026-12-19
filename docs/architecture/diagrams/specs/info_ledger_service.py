from svgkit import Tables

d = Tables("ledger-service · data", "Every reference is handled once: as a Posting or as a Posting Refusal.", ncols=2)
d.table("POSTING", "c", [
    ("id", "string", "PK"), ("public_id", "string", "UK"), ("exchange_id", "string?", ""),
    ("deposit_address", "string?", ""), ("reference", "string", "UK"), ("description", "string", ""),
    ("fingerprint", "SHA-256", ""), ("posted_at", "datetime", ""),
], note="One balanced double-entry Posting. Exchange ID or Deposit Address is set.")
d.table("POSTING_ENTRY", "c", [
    ("id", "string", "PK"), ("posting_id", "", "→ POSTING"), ("line", "int", "UK with posting_id"),
    ("account", "one of nine Ledger accounts", ""), ("side", "DEBIT | CREDIT", ""), ("asset", "string", ""),
    ("amount", "decimal > 0", ""),
], note="Debits equal credits per Asset within a Posting.")
d.table("POSTING_REFERENCE", "n", [
    ("reference", "string", "PK"), ("handled_at", "datetime", ""),
], note="Every reference handled; points at a Posting or a Posting Refusal by reference.")
d.table("POSTING_REFUSAL", "e", [
    ("id", "string", "PK"), ("exchange_id", "string?", ""), ("deposit_address", "string?", ""),
    ("reference", "string", "UK"), ("fingerprint", "SHA-256", ""),
    ("reason", "UNBALANCED | AMOUNT_EXCEEDS_…", ""), ("refused_at", "datetime", ""),
], note="A request that could not be posted, kept for audit.")
