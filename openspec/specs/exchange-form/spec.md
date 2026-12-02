# exchange-form Specification

## Purpose

The Guest's exchange form on the website's home page: picking the pair, entering an amount on either side and seeing the Estimate with the pair's minimum and maximum. The details the Guest gives next, and the creation of the Exchange, are in the exchange-creation-website capability.

## Requirements

### Requirement: Assets are shown with their network
The form SHALL offer the Assets exchange-service lists, each labelled with its coin and its network: a coin native to its network names the network (BTC on Bitcoin, ETH on Ethereum), and a token on Ethereum names ERC-20 (USDT on ERC-20, USDC on ERC-20).

#### Scenario: Asset labels
- **WHEN** the form has loaded the Assets BTC on Bitcoin, ETH on Ethereum, USDT on Ethereum and USDC on Ethereum
- **THEN** the send and receive pickers label them "BTC on Bitcoin", "ETH on Ethereum", "USDT on ERC-20" and "USDC on ERC-20"

#### Scenario: Only listed pairs can be picked
- **WHEN** the Guest picks a send Asset
- **THEN** the receive picker offers only the Assets that form a listed pair with it, never the send Asset itself

#### Scenario: Assets cannot be loaded
- **WHEN** exchange-service cannot answer the Assets or the pairs
- **THEN** the form says the exchange is not available right now and to try again later, and offers no picker

### Requirement: The pair's minimum and maximum are shown
The form SHALL show the chosen pair's minimum and maximum, each with its Asset, as exchange-service answers them, and refresh them when the pair changes.

#### Scenario: Limits for the chosen pair
- **WHEN** the pair BTC to ETH is chosen and exchange-service answers a minimum of 0.00010061 BTC and a maximum of 100 BTC
- **THEN** the form shows the minimum 0.00010061 BTC and the maximum 100 BTC

#### Scenario: Pair changes
- **WHEN** the Guest changes the pair
- **THEN** the form asks exchange-service for the new pair's limits and shows them

### Requirement: The Estimate follows the amount on either side
When the Guest enters an amount on the send side, the form SHALL show exchange-service's Estimate as the receive amount; when they enter it on the receive side, it SHALL show the send amount exchange-service answers. It SHALL ask again when the pair or the entered amount changes.

#### Scenario: Amount on the send side
- **WHEN** the Guest enters 0.5 as the BTC to send for ETH and exchange-service answers a receive amount of 9.93905 ETH
- **THEN** the receive field shows 9.93905

#### Scenario: Amount on the receive side
- **WHEN** the Guest enters 10 as the ETH to receive for BTC and exchange-service answers a send amount of 0.50306588 BTC
- **THEN** the send field shows 0.50306588

#### Scenario: Pair changes with an amount entered
- **WHEN** the Guest has entered an amount and changes the pair
- **THEN** the form asks for an Estimate of the same amount, on the same side, for the new pair

#### Scenario: Answers arrive out of order
- **WHEN** the Guest changes the amount while an earlier Estimate is still on its way
- **THEN** only the Estimate for the latest amount and pair is shown

### Requirement: Amounts the form refuses
The form SHALL refuse, inline beside the field and with no Estimate shown, an amount that is not a positive plain decimal or that has more decimal places than the Asset of its side allows (trailing zeros not counted), without calling exchange-service. It SHALL also refuse inline an amount exchange-service answers is below the minimum or above the maximum, with exchange-service's message naming the limit. The field SHALL keep what the Guest typed.

#### Scenario: Too many decimal places
- **WHEN** the Guest enters 0.123456789 as the BTC to send
- **THEN** the form says BTC allows at most 8 decimal places, the field still shows 0.123456789, no Estimate is shown and exchange-service is not asked

#### Scenario: Trailing zeros
- **WHEN** the Guest enters 0.5000000000 as the BTC to send
- **THEN** the form asks exchange-service for an Estimate

#### Scenario: Not a positive plain decimal
- **WHEN** the Guest enters `0`, `abc`, `1e-3`, `1,5`, `.5` or `1.` as an amount
- **THEN** the form says the amount must be a positive number such as 0.5, keeps what was typed, and exchange-service is not asked

#### Scenario: Outside the limits
- **WHEN** the Guest enters an amount exchange-service refuses as below the minimum or above the maximum
- **THEN** the form shows exchange-service's message naming the limit beside the field, keeps what was typed and shows no Estimate

#### Scenario: Venue unavailable
- **WHEN** exchange-service answers that the Venue is unavailable
- **THEN** the form says the Estimate is not available right now and to try again later, and keeps what was typed

#### Scenario: Field cleared
- **WHEN** the Guest empties the amount field
- **THEN** no message and no Estimate are shown

### Requirement: The Estimate is not presented as a guarantee
The form SHALL say, beside the Estimate, that it is not a guarantee and that the final amount can differ because the rate floats until the deposit is exchanged. The form SHALL show no fee line.

#### Scenario: Notice and no fee
- **WHEN** the form shows an Estimate
- **THEN** it shows the notice that the Estimate is not a guarantee and why the final amount can differ, and no text on the page mentions a fee

### Requirement: A link opens the form with a pair
The home page SHALL take the pair from its `send` and `receive` query parameters, in any letter case, and open the form with that pair chosen. A link naming an unknown Asset, the same Asset on both sides or a pair exchange-service does not list SHALL open the form with the default pair, BTC to ETH.

#### Scenario: Pair link
- **WHEN** a Guest opens `/?send=usdt&receive=btc`
- **THEN** the form opens with USDT on ERC-20 to send and BTC on Bitcoin to receive

#### Scenario: Link with an unusable pair
- **WHEN** a Guest opens `/?send=ETH&receive=ETH` or `/?send=DOGE&receive=BTC`
- **THEN** the form opens with BTC to send and ETH to receive
