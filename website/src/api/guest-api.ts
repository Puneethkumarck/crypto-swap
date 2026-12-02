"use client";

import {
  assets,
  createExchange as postExchange,
  estimate,
  limits,
  pairs,
  type AssetResponse,
  type CryptoAmountResponse,
  type EstimateResponse,
  type ExchangeResponse,
} from "./generated";

// The website's only door to exchange-service: the generated client (ADR-0010), with every optional field
// of the OpenAPI document narrowed to what the form needs. An answer missing a field is a failed answer.
// It names the action secret, which it sends straight to exchange-service, so it is browser code (ADR-0012).

export type AssetCode = NonNullable<AssetResponse["asset"]>;
export type Network = NonNullable<AssetResponse["network"]>;
export type Side = NonNullable<EstimateResponse["side"]>;

export type Asset = { code: AssetCode; network: Network; decimals: number };
export type Pair = { send: AssetCode; receive: AssetCode };
export type CryptoAmount = { value: string; asset: AssetCode };
export type Limits = { minimum: CryptoAmount; maximum: CryptoAmount };
export type Estimate = Limits & { side: Side; sendAmount: CryptoAmount; receiveAmount: CryptoAmount };
export type EstimateQuery = { pair: Pair; side: Side; amount: string };
export type Status = NonNullable<ExchangeResponse["status"]>;
export type Exchange = {
  exchangeId: string;
  status: Status;
  pair: Pair;
  side: Side;
  sendAmount: CryptoAmount;
  receiveAmount: CryptoAmount;
  depositAddress: string;
  depositDeadline: string;
};
// What the Guest asks for. An empty Refund Address or email was not given and is left out.
export type CreationRequest = EstimateQuery & { recipientAddress: string; refundAddress?: string; email?: string };
// Made once by the browser and sent again unchanged on every retry of the same request (ADR-0012).
export type CreationAttempt = { idempotencyKey: string; actionSecret: string };

export type Failure =
  // fields: the request fields exchange-service named as malformed, when it named any.
  | { kind: "refused"; code: string; message: string; fields?: string[] }
  | { kind: "unavailable" }
  | { kind: "failed" }
  | { kind: "aborted" };
export type Result<T> = { ok: true; value: T } | { ok: false; failure: Failure };

type Answer = { data?: unknown; error?: unknown; response?: Response };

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
  if (response.status < 500 && typeof error?.code === "string" && typeof error.message === "string") {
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

function toExchange(data: ExchangeResponse | undefined): Exchange | undefined {
  const pair = toPair(data);
  const sendAmount = toAmount(data?.sendAmount);
  const receiveAmount = toAmount(data?.receiveAmount);
  if (!data?.exchangeId || !data.status || !data.side || !data.depositAddress || !data.depositDeadline) {
    return undefined;
  }
  return pair && sendAmount && receiveAmount
    ? {
        exchangeId: data.exchangeId,
        status: data.status,
        pair,
        side: data.side,
        sendAmount,
        receiveAmount,
        depositAddress: data.depositAddress,
        depositDeadline: data.depositDeadline,
      }
    : undefined;
}
