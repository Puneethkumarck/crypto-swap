package com.cryptoswap.custody.domain.depositaddress;

import java.time.Duration;

@FunctionalInterface
public interface Pause {

  void pause(Duration duration);
}
