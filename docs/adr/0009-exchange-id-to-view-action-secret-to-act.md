# The Exchange ID lets you view; a separate secret lets you act

A Guest has no account, so something they hold must stand in for a login. We split it in two. The Exchange ID opens a read-only status page and is safe to quote to support or paste in a chat. Approving or declining a new Estimate (ADR-0003) and giving a Refund Address (ADR-0004) need an action secret as well. The secret is part of the link the Guest is shown and asked to save when the Exchange is created, and the website keeps it in the browser that created the Exchange. We store only a hash of it, and operators never see it.

We chose this over using the Exchange ID alone, which is simpler but lets anyone the Guest has shared the ID with, including someone posing as support, decide where a refund is sent.

## Consequences

- This refines ADR-0007: the status page reachable by Exchange ID shows the request, but the Guest answers it through their saved link or a link in our email.
- Each email notice carries its own freshly made action token, stored as a hash, because the original secret cannot be recovered to put in an email.
- A Guest who lost the saved link and gave no email cannot act alone. An operator can reissue an action link after checking that the Guest owns the deposit, or set the Refund Address for them with a recorded reason. Both are audited.
- Delegates (ADR-0006) are unaffected: they give their answers at creation.

ADR-0012 refines this: the browser generates the action secret and sends it once at creation, so we never return it; and the Exchange ID is random so status pages cannot be guessed.

An action token (#41) lives as long as the action secret it stands in for. It does not expire, it is good for any action on its own Exchange rather than one purpose, and use does not spend it. What a token can do is bounded by the Exchange itself, which takes an answer only while its approval is open and a Refund Address only while none is on file, so a stale token can do nothing once the Guest has acted. An expiry would contradict ADR-0004, under which a claim in Refund Pending does not expire. A single-purpose token would break a Guest who declines from the approval email and is then asked for a Refund Address. A spent token would refuse a retry with the same `Idempotency-Key`. The risk accepted is a refund redirected by someone who later gets an old email or saved link while the Exchange still waits for an address; the levers kept for later are an operator check of a late Refund Address and an operator action that revokes an Exchange's tokens. `exchange_action_token` keeps each token's purpose and issue time, so either can be added without a migration.

An operator can email a Guest a new action token (#43), to an address the operator enters once the deposit is checked to be the Guest's, while the Exchange waits for the Guest's answer or Refund Address. A reissue adds a token and revokes none, nor the action secret; when a link may be in the wrong hands, the operator sets the Refund Address instead (#42), after which no credential can redirect the refund. The address stays with the reissue and does not become the Exchange's email.
