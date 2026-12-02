// What several pages must tell a Guest in the same words, written once: the checks and the network (How it
// works and the FAQ), and that the Estimate is not a guarantee (the exchange form and the status page).

export function ChecksNotice() {
  return (
    <p>
      No sign-up does not mean no checks. We screen every Recipient Address and every deposit, and we may ask you for
      verification before your Exchange continues. If we do, the status page tells you, and you send the documents to
      support by email, quoting your Exchange ID.
    </p>
  );
}

export function EstimateNotice({ className }: { className?: string }) {
  return (
    <p className={className}>
      The Estimate is not a guarantee. Rates float, so the amount you receive is set when your deposit is exchanged and
      can be higher or lower than shown.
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
