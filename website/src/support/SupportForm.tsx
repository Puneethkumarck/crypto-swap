"use client";

import { useId, useState, type FormEvent } from "react";

import { supportMailto } from "./support-mailto";

// Writes to support through the Guest's own mail client: nothing is sent to a backend.

export type MailtoOpener = (link: string) => void;

const openInMailClient: MailtoOpener = (link) => window.location.assign(link);

export function SupportForm({
  address,
  openMailto = openInMailClient,
}: {
  address: string;
  openMailto?: MailtoOpener;
}) {
  const ids = useId();
  const [message, setMessage] = useState("");
  const [exchangeId, setExchangeId] = useState("");
  const [missingMessage, setMissingMessage] = useState(false);

  const send = (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    if (message.trim() === "") {
      setMissingMessage(true);
      return;
    }
    setMissingMessage(false);
    openMailto(supportMailto(address, { message, exchangeId }));
  };

  const messageError = `${ids}-message-error`;
  return (
    <form className="support-form" aria-label="Write to support" noValidate onSubmit={send}>
      <label className="support-form__field">
        <span className="support-form__label">Exchange ID (optional)</span>
        <input
          name="exchangeId"
          autoComplete="off"
          spellCheck={false}
          value={exchangeId}
          onChange={(event) => setExchangeId(event.target.value)}
        />
      </label>
      <label className="support-form__field">
        <span className="support-form__label">Message</span>
        <textarea
          name="message"
          rows={6}
          value={message}
          aria-invalid={missingMessage}
          aria-describedby={missingMessage ? messageError : undefined}
          onChange={(event) => setMessage(event.target.value)}
        />
      </label>
      {missingMessage && (
        <p id={messageError} className="support-form__message" role="alert">
          Write a message for support.
        </p>
      )}
      <button type="submit">Open in my mail app</button>
    </form>
  );
}
