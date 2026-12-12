# crypto-swap

A no-sign-up crypto exchange: a Guest sends one coin and receives another in their own wallet, while we run the execution ourselves on external Venues.

## Language

**Exchange**:
The record of one Guest swap, from Estimate through deposit to payout, identified by its Exchange ID.
_Avoid_: Order, swap, transaction (as nouns for this record)

**Asset**:
A coin on a specific network, such as USDT on Tron; every amount in an Exchange and the Ledger is counted in one Asset.
_Avoid_: Currency, token (unqualified), coin (when the network matters)

**Margin**:
Our earnings on an Exchange, built into the Estimate's rate together with the network and Venue fees we pay; the Guest is shown no separate fee.
_Avoid_: Fee, commission, spread (as the name for our earnings)

**Ledger**:
Our double-entry record of where every coin is and whose it is, across custody, the Venue, fees, Margin, what we owe Guests, and what we owe the senders of deposits no Exchange holds (`OWED_TO_UNKNOWN_SENDERS`, whose balance is what those deposits still wait to be returned), and what we have lost (`LOSSES`, posted only by a Write-off an operator approved; ADR-0031).
_Avoid_: Books, balance sheet, accounting

**Posting**:
One balanced entry in the Ledger recording a single movement of funds, such as a deposit received, a sweep or a fee.
_Avoid_: Transaction, journal line

**Write-off**:
A loss recorded against `LOSSES` in the Ledger: coins gone with no one to owe them to. It waits as pending until an operator approves it, which posts it, or rejects it, which posts nothing.
_Avoid_: Loss posting, adjustment, write-down

**Status**:
What the Guest sees of an Exchange's progress: Waiting, Confirming, Exchanging, Sending, Finished, or one of Awaiting Approval, Verifying, Failed, Refund Pending, Refunded, Expired. While an **Extra deposit** of the Exchange is open, or a **Cooldown deposit** is under review, the Status shown is Verifying whatever the Stage; otherwise, while a **Cooldown deposit** waits for a Refund Address or is in the holding wallet, it is Refund Pending. The Stage's own Status is kept as `ownStatus`.
_Avoid_: State (for the Guest-facing value)

**Extra deposit**:
A deposit to an Exchange's Deposit Address that the Exchange did not take as its own: another Asset than the one sent, or a second transfer. It gets its own record and Workflow and is posted to `OWED_TO_GUESTS`; one received while the Exchange is in progress, or in another Asset, is returned or closed by an operator, and a **Cooldown deposit** is refunded.
_Avoid_: Irregular deposit (for the record), overpayment

**Cooldown deposit**:
An **Extra deposit** in the Exchange's own Asset, sent once the Exchange is Finished or Refunded, or Expired after its late-deposit window. It is posted, screened and refunded to the Refund Address on file once that address is screened again, less the network-fee estimate for BTC and ETH, with the Exchange's Status unchanged. One that screening holds or refuses is under review until it settles, with the Exchange shown as Verifying: an operator refunds it, keeps it (blocked, with a report due) or, when the screening vendor could not answer, has it screened again. With no Refund Address on file it waits in Refund Pending; the Guest gives an address on the status page, or after the holding-move delay it is moved to the holding wallet (if it pays twice the network fee; otherwise nothing is refunded), lets the Deposit Address go, and is refunded from the holding wallet once an operator releases the address the Guest gives and it is screened again. A refund whose address screening does not clear waits for an operator, who retries it or gives another Refund Address. It keeps the Deposit Address until it settles or is moved, and either restarts the cooldown.
_Avoid_: Late deposit (that is a first deposit inside the late-deposit window)

**Stage**:
Our internal, finer-grained position of an Exchange (for example swept to Venue, credited on Venue); every Stage maps to exactly one Status.
_Avoid_: Step, phase, sub-status

**Guest**:
A person who uses crypto-swap without an account.
_Avoid_: User, customer, visitor

**Deposit Address**:
The address, held for us by the custody vendor, that a Guest sends coins to for one Exchange; it may be reused for a later Exchange after a cooldown.
_Avoid_: Wallet address, pay-in address

**Recipient Address**:
The Guest's own address that receives the coins bought for their Exchange.
_Avoid_: Destination, payout address, withdrawal address

**Refund Address**:
The Guest's address for returning their deposit when an Exchange cannot complete; given at creation or later through the refund form. It is screened again before each refund is sent and before the deposit is returned from the Venue; one that screening does not clear waits for an operator, who may give another.
_Avoid_: Return address

**Venue**:
An external exchange where we trade one coin for another on an Exchange's behalf, such as Binance.
_Avoid_: Liquidity provider, LP, provider

**Venue Order**:
An order we place on a Venue for one Exchange; an Exchange may have several, as unfilled remainders are re-priced.
_Avoid_: Order (unqualified), trade

**Estimate**:
The amount a Guest is told they will probably receive; on a floating rate it is not a guarantee.
_Avoid_: Quote

**Delegate**:
An AI agent that uses crypto-swap on a Guest's behalf; the Guest remains the person the Exchange belongs to.
_Avoid_: Bot, agent user, API client

**Minimum Receive**:
The lowest Estimate at which a Delegate is willing for its Exchange to proceed, stated when the Exchange is created; it is not a guarantee of the amount paid out.
_Avoid_: Slippage, limit, guaranteed amount, floor
