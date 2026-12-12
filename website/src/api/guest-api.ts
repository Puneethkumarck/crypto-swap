"use client";

import {
  answerApproval as postApproval,
  assets,
  createExchange as postExchange,
  estimate,
  exchange,
  giveRefundAddress as postRefundAddress,
  limits,
  pairs,
  type ApprovalRequest,
  type ApprovalResponse,
  type AssetResponse,
  type CryptoAmountResponse,
  type DepositResponse,
  type EstimateResponse,
  type ExchangeResponse,
  type LaterDepositResponse,
  type PayoutResponse,
  type RefundResponse,
} from "./generated";

// The website's only door to exchange-service: the generated client (ADR-0010), with every optional field
// of the OpenAPI document narrowed to what the pages need. An answer missing a field is a failed answer.
// It names the action secret, which it sends straight to exchange-service, so it is browser code (ADR-0012): with a
// creation, with the Refund Address an Exchange in Refund Pending waits for (#31), and with the Guest's answer to the
// new Estimate an Exchange in Awaiting Approval waits for (#32).

export type AssetCode = NonNullable<AssetResponse["asset"]>;
export type Network = NonNullable<AssetResponse["network"]>;
export type Side = NonNullable<EstimateResponse["side"]>;

export type Asset = { code: AssetCode; network: Network; decimals: number };
export type Pair = { send: AssetCode; receive: AssetCode };
export type CryptoAmount = { value: string; asset: AssetCode };
export type Limits = { minimum: CryptoAmount; maximum: CryptoAmount };
export type Estimate = Limits & { side: Side; sendAmount: CryptoAmount; receiveAmount: CryptoAmount };
export type EstimateQuery = { pair: Pair; side: Side; amount: string };
// The deposit exchange-service has seen for an Exchange, with the confirmations it has and those it needs.
export type Deposit = {
  transactionHash: string;
  amount: CryptoAmount;
  confirmations: number;
  requiredConfirmations: number;
};
// The payout once the Venue confirmed it: its transaction hash and the amount the Guest received.
export type Payout = { transactionHash: string; amount: CryptoAmount };
// The refund of a deposit outside the pair's limits to the Refund Address (#30), its state kept as exchange-service
// names it: REFUNDING, REFUNDED, NOTHING_TO_REFUND, or NO_REFUND_ADDRESS while Refund Pending waits for one (#31). The amount sent is there once the refund is
// requested, and the transaction hash once custody-service confirmed it.
export type Refund = { state: string; amount?: CryptoAmount; transactionHash?: string };
// A later deposit to the Deposit Address (#170): its amount, when it arrived and its refund's state as exchange-service
// names it, with what was sent and its hash once refunded, and whether its refund waits for an operator (#208).
export type LaterDeposit = {
  amount: CryptoAmount;
  receivedAt: string;
  state: string;
  delayed?: true;
  refundedAmount?: CryptoAmount;
  transactionHash?: string;
};
// The new Estimate an Exchange in Awaiting Approval asks the Guest to answer (#32): the amount received, the new receive
// amount and the deadline for the answer, with the answer once one is on file. The original Estimate is the Exchange's
// own send and receive amounts.
export type ApprovalAnswer = ApprovalRequest["answer"];
export type Approval = {
  received: CryptoAmount;
  receive: CryptoAmount;
  deadline: string;
  answer?: NonNullable<ApprovalResponse["answer"]>;
};
export type KnownStatus = NonNullable<ExchangeResponse["status"]>;
// The Status is not checked against the document's enum, so a Status added to exchange-service first is
// shown by its own name rather than failing the read.
export type Exchange = Pair & {
  exchangeId: string;
  status: string;
  side: Side;
  sendAmount: CryptoAmount;
  receiveAmount: CryptoAmount;
  depositAddress: string;
  depositDeadline: string;
  // Left out until exchange-service has seen a deposit.
  deposit?: Deposit;
  // Present while the Exchange waits for an operator because a step took longer than it should; left out otherwise,
  // as when the answer does not say.
  delayed?: true;
  // Why an Exchange in Verifying is held, kept as exchange-service names it, as the Status is; left out otherwise.
  verifyingReason?: string;
  // The Stage's own Status, which differs from status while an extra deposit holds the Exchange in Verifying; the
  // panels follow it. Left out when the answer does not say.
  ownStatus?: string;
  // Left out until the Venue confirmed the payout.
  payout?: Payout;
  // Why the Exchange is Failed, kept as exchange-service names it; left out otherwise.
  failedReason?: string;
  // Left out until a refund is due.
  refund?: Refund;
  // Present only while the Exchange is in Awaiting Approval.
  approval?: Approval;
  // Later deposits to the Deposit Address, oldest first; left out when there are none.
  laterDeposits?: LaterDeposit[];
};
// What the Guest asks for. An empty Refund Address or email was not given and is left out.
export type CreationRequest = EstimateQuery & { recipientAddress: string; refundAddress?: string; email?: string };
// Made once by the browser and sent again unchanged on every retry of the same request (ADR-0012).
export type CreationAttempt = { idempotencyKey: string; actionSecret: string };

export type Failure =
  // fields: the request fields exchange-service named as malformed, when it named any.
  | { kind: "refused"; code: string; message: string; fields?: string[] }
  | { kind: "not found" }
  | { kind: "unavailable" }
  | { kind: "failed" }
  | { kind: "aborted" };
export type Result<T> = { ok: true; value: T } | { ok: false; failure: Failure };

type Answer = { data?: unknown; error?: unknown; response?: Response };

const NOT_FOUND = 404;
// The one answer that says no Exchange has the Exchange ID. exchange-service answers other 404s in the same body,
// such as a route it does not have, and those say nothing about the Exchange.
const UNKNOWN_EXCHANGE = "CSW-EXC-0019";
const SERVICE_UNAVAILABLE = 503;
const FAILED: Result<never> = { ok: false, failure: { kind: "failed" } };

// Empty means the page's own origin, which serves both the website and exchange-service's /v1/guest/** (ADR-0023).
// Set it only in local development, where they run on different ports.
function baseUrl(): string {
  return (process.env.NEXT_PUBLIC_EXCHANGE_API_URL || window.location.origin).replace(/\/+$/, "");
}

export async function listAssets(signal?: AbortSignal): Promise<Result<Asset[]>> {
  const answer = await assets({ baseUrl: baseUrl(), signal });
  return read(answer, signal, (data) => listOf(data, toAsset));
}

export async function listPairs(signal?: AbortSignal): Promise<Result<Pair[]>> {
  const answer = await pairs({ baseUrl: baseUrl(), signal });
  return read(answer, signal, (data) => listOf(data, (item) => toPair(item as Partial<Pair>)));
}

export async function getLimits(pair: Pair, signal?: AbortSignal): Promise<Result<Limits>> {
  const answer = await limits({ baseUrl: baseUrl(), signal, query: pair });
  return read(answer, signal, (data) => toLimits(data as Partial<Limits>));
}

export async function getEstimate(query: EstimateQuery, signal?: AbortSignal): Promise<Result<Estimate>> {
  const answer = await estimate({
    baseUrl: baseUrl(),
    signal,
    query: { send: query.pair.send, receive: query.pair.receive, side: query.side, amount: query.amount },
  });
  return read(answer, signal, (data) => toEstimate(data as EstimateResponse));
}

export async function createExchange(request: CreationRequest, attempt: CreationAttempt): Promise<Result<Exchange>> {
  const answer = await postExchange({
    baseUrl: baseUrl(),
    headers: { "Idempotency-Key": attempt.idempotencyKey },
    body: {
      send: request.pair.send,
      receive: request.pair.receive,
      side: request.side,
      amount: request.amount,
      recipientAddress: request.recipientAddress,
      ...(request.refundAddress ? { refundAddress: request.refundAddress } : {}),
      ...(request.email ? { email: request.email } : {}),
      actionSecret: attempt.actionSecret,
    },
  });
  return read(answer, undefined, (data) => toExchange(data as ExchangeResponse));
}

export async function getExchange(exchangeId: string, signal?: AbortSignal): Promise<Result<Exchange>> {
  const answer = await exchange({ baseUrl: baseUrl(), signal, path: { exchangeId } });
  return read(answer, signal, (data) => toExchange(data as ExchangeResponse | undefined));
}

// Gives the Refund Address an Exchange in Refund Pending waits for, with the action secret that proves the Guest may
// act on it (#31, ADR-0009). Answers the Exchange as exchange-service then reads it, its refund under way. The key is
// made once for this address and sent again unchanged on every retry of it, so a retry whose first answer was lost is
// answered as the first was.
export async function giveRefundAddress(
  exchangeId: string,
  refundAddress: string,
  actionSecret: string,
  idempotencyKey: string,
): Promise<Result<Exchange>> {
  const answer = await postRefundAddress({
    baseUrl: baseUrl(),
    headers: { "Idempotency-Key": idempotencyKey },
    path: { exchangeId },
    body: { refundAddress, actionSecret },
  });
  return read(answer, undefined, (data) => toExchange(data as ExchangeResponse));
}

// Gives the Guest's answer to the new Estimate an Exchange in Awaiting Approval waits for, with the action secret that
// proves the Guest may act on it (#32, ADR-0009). Answers the Exchange as exchange-service then reads it, the answer on
// file. The key is made once for this answer and sent again unchanged on every retry of it.
export async function answerApproval(
  exchangeId: string,
  answer: ApprovalAnswer,
  actionSecret: string,
  idempotencyKey: string,
): Promise<Result<Exchange>> {
  const response = await postApproval({
    baseUrl: baseUrl(),
    headers: { "Idempotency-Key": idempotencyKey },
    path: { exchangeId },
    body: { answer, actionSecret },
  });
  return read(response, undefined, (data) => toExchange(data as ExchangeResponse));
}

function read<T>(answer: Answer, signal: AbortSignal | undefined, narrow: (data: unknown) => T | undefined): Result<T> {
  if (signal?.aborted) {
    return { ok: false, failure: { kind: "aborted" } };
  }
  const { response } = answer;
  if (!response) {
    return FAILED;
  }
  if (response.ok) {
    const value = narrow(answer.data);
    return value === undefined ? FAILED : { ok: true, value };
  }
  if (response.status === SERVICE_UNAVAILABLE) {
    return { ok: false, failure: { kind: "unavailable" } };
  }
  const error = answer.error as { code?: unknown; message?: unknown; details?: { errors?: unknown } } | undefined;
  if (typeof error?.code !== "string" || typeof error.message !== "string") {
    // An error without exchange-service's body, such as a 404 from a proxy or a page in between, says
    // nothing about what was asked: not even whether the Exchange exists.
    return FAILED;
  }
  if (response.status === NOT_FOUND) {
    // Telling a Guest who may have deposited that their Exchange does not exist is worse than trying again.
    return error.code === UNKNOWN_EXCHANGE ? { ok: false, failure: { kind: "not found" } } : FAILED;
  }
  if (response.status < 500) {
    const errors = error.details?.errors;
    const fields = errors && typeof errors === "object" ? Object.keys(errors) : [];
    return {
      ok: false,
      failure: {
        kind: "refused",
        code: error.code,
        message: error.message,
        ...(fields.length > 0 ? { fields } : {}),
      },
    };
  }
  return FAILED;
}

function listOf<T>(data: unknown, narrow: (item: unknown) => T | undefined): T[] | undefined {
  if (!Array.isArray(data)) {
    return undefined;
  }
  const items = data.map(narrow);
  return items.every((item) => item !== undefined) ? (items as T[]) : undefined;
}

function toAsset(item: unknown): Asset | undefined {
  const { asset, network, decimals } = (item ?? {}) as AssetResponse;
  return asset && network && decimals !== undefined ? { code: asset, network, decimals } : undefined;
}

function toPair(item: Partial<Pair> | undefined): Pair | undefined {
  return item?.send && item.receive ? { send: item.send, receive: item.receive } : undefined;
}

function toAmount(amount: CryptoAmountResponse | undefined): CryptoAmount | undefined {
  return amount?.value && amount.asset ? { value: amount.value, asset: amount.asset } : undefined;
}

function toLimits(data: { minimum?: CryptoAmountResponse; maximum?: CryptoAmountResponse } | undefined) {
  const minimum = toAmount(data?.minimum);
  const maximum = toAmount(data?.maximum);
  return minimum && maximum ? { minimum, maximum } : undefined;
}

function toEstimate(data: EstimateResponse | undefined): Estimate | undefined {
  const bounds = toLimits(data);
  const sendAmount = toAmount(data?.sendAmount);
  const receiveAmount = toAmount(data?.receiveAmount);
  return bounds && data?.side && sendAmount && receiveAmount
    ? { side: data.side, sendAmount, receiveAmount, ...bounds }
    : undefined;
}

function toDeposit(data: DepositResponse): Deposit | undefined {
  const amount = toAmount(data.amount);
  const { transactionHash, confirmations, requiredConfirmations } = data;
  return transactionHash && amount && typeof confirmations === "number" && typeof requiredConfirmations === "number"
    ? { transactionHash, amount, confirmations, requiredConfirmations }
    : undefined;
}

function toPayout(data: PayoutResponse): Payout | undefined {
  const amount = toAmount(data.amount);
  return data.transactionHash && amount ? { transactionHash: data.transactionHash, amount } : undefined;
}

function toRefund(data: RefundResponse): Refund | undefined {
  if (!data.state) {
    return undefined;
  }
  const amount = data.amount ? toAmount(data.amount) : undefined;
  if (data.amount && !amount) {
    return undefined;
  }
  return {
    state: data.state,
    ...(amount ? { amount } : {}),
    ...(data.transactionHash ? { transactionHash: data.transactionHash } : {}),
  };
}

function toApproval(data: ApprovalResponse): Approval | undefined {
  const received = toAmount(data.received);
  const receive = toAmount(data.receive);
  return received && receive && data.deadline
    ? { received, receive, deadline: data.deadline, ...(data.answer ? { answer: data.answer } : {}) }
    : undefined;
}

function toLaterDeposit(data: LaterDepositResponse): LaterDeposit | undefined {
  const amount = toAmount(data.amount);
  const refundedAmount = data.refundedAmount ? toAmount(data.refundedAmount) : undefined;
  if (!amount || !data.receivedAt || !data.state || (data.refundedAmount && !refundedAmount)) {
    return undefined;
  }
  return {
    amount,
    receivedAt: data.receivedAt,
    state: data.state,
    ...(data.delayed === true ? { delayed: true as const } : {}),
    ...(refundedAmount ? { refundedAmount } : {}),
    ...(data.transactionHash ? { transactionHash: data.transactionHash } : {}),
  };
}

function toExchange(data: ExchangeResponse | undefined): Exchange | undefined {
  const pair = toPair(data);
  const sendAmount = toAmount(data?.sendAmount);
  const receiveAmount = toAmount(data?.receiveAmount);
  if (!data?.exchangeId || !data.status || !data.side || !data.depositAddress || !data.depositDeadline) {
    return undefined;
  }
  // A deposit that is answered but cannot be read fails the answer, as any other field does.
  const deposit = data.deposit ? toDeposit(data.deposit) : undefined;
  if (data.deposit && !deposit) {
    return undefined;
  }
  const payout = data.payout ? toPayout(data.payout) : undefined;
  if (data.payout && !payout) {
    return undefined;
  }
  const refund = data.refund ? toRefund(data.refund) : undefined;
  if (data.refund && !refund) {
    return undefined;
  }
  const approval = data.approval ? toApproval(data.approval) : undefined;
  if (data.approval && !approval) {
    return undefined;
  }
  const laterDeposits = data.laterDeposits?.map(toLaterDeposit);
  if (laterDeposits?.some((deposit) => !deposit)) {
    return undefined;
  }
  return pair && sendAmount && receiveAmount
    ? {
        exchangeId: data.exchangeId,
        status: data.status,
        ...pair,
        side: data.side,
        sendAmount,
        receiveAmount,
        depositAddress: data.depositAddress,
        depositDeadline: data.depositDeadline,
        ...(deposit ? { deposit } : {}),
        ...(data.delayed === true ? { delayed: true as const } : {}),
        ...(data.verifyingReason ? { verifyingReason: data.verifyingReason } : {}),
        ...(data.ownStatus ? { ownStatus: data.ownStatus } : {}),
        ...(payout ? { payout } : {}),
        ...(data.failedReason ? { failedReason: data.failedReason } : {}),
        ...(refund ? { refund } : {}),
        ...(approval ? { approval } : {}),
        ...(laterDeposits?.length ? { laterDeposits: laterDeposits as LaterDeposit[] } : {}),
      }
    : undefined;
}
