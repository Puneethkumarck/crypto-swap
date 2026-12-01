// The two things How it works and the FAQ must both tell a Guest, written once so the pages say the same.

export function ChecksNotice() {
  return (
    <p>
      No sign-up does not mean no checks. We screen every Recipient Address and every deposit, and we may ask you for
      verification before your Exchange continues. If we do, the status page tells you, and you send the documents to
      support by email, quoting your Exchange ID.
    </p>
  );
}

export function NetworkWarning() {
  return (
    <p>
      Send your deposit only on the network shown with the Deposit Address, and only the coin shown. USDT and USDC are
      accepted on ERC-20 (Ethereum) only. Coins sent on another network may be lost; a deposit we do receive in the
      wrong coin stops for a person to review.
    </p>
  );
}
