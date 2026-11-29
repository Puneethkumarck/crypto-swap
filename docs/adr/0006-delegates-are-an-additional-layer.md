# Delegates are an additional layer over the Guest API

AI agents can use crypto-swap as Delegates acting for a Guest, through an API-key-gated surface and an MCP server that wrap the same public API the website calls. This is a layer added after v1, not a change to the v1 plan: the Exchange lifecycle, Ledger, Venue execution and Ops Console are unchanged, and website Guests still need no sign-up. A Delegate is not a Guest, so the subject of KYC and AML screening, which are our obligations under ADR-0001, remains a person.

A Delegate must give a Refund Address and a Minimum Receive when it creates an Exchange. On a Delegate-created Exchange the Minimum Receive replaces the 2% adverse-drift check (ADR-0003): before the sweep, the Workflow proceeds when the fresh Estimate is at or above the Minimum Receive and refunds otherwise, without entering Awaiting Approval. On the website the Guest approves or declines the new Estimate in that Status; for a Delegate-created Exchange the Minimum Receive is the Guest's answer given in advance, so the Exchange does not wait up to 24 hours for a person who is not watching. This is the only place the layer changes core behaviour. The Minimum Receive is tested against an Estimate, so like the Estimate it is not a guarantee of the amount paid out.

Delegates need an API key because each new Exchange takes a Deposit Address from a bounded pool (ADR-0004) and there is no account to rate-limit.

## Considered Options

- **Treat a Delegate as a Guest**: no new term, but leaves no person answerable for KYC and refunds.
- **A separate Delegate backend**: isolates the layer, but duplicates creation and Status rules that must stay identical to the website's.
- **Anonymous Delegate access**: keeps no-sign-up everywhere, but lets automated callers exhaust Deposit Addresses.

## Consequences

v1 must leave room for the layer: an idempotency key on Exchange creation, the website calling the public API rather than a private path, a channel recorded on each Exchange (web or Delegate), and Status changes published through the outbox so webhooks can be added as a consumer.
