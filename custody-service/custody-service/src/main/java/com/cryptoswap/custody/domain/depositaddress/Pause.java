package com.cryptoswap.custody.domain.depositaddress;

import java.time.Duration;

// Waits between two looks at a reservation another request holds, with no transaction open.
@FunctionalInterface
public interface Pause {

  void pause(Duration duration);
}
