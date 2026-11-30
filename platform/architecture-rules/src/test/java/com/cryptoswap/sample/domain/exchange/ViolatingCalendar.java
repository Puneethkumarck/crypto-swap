package com.cryptoswap.sample.domain.exchange;

import java.util.Calendar;

public class ViolatingCalendar {

  public Calendar createdAt() {
    return Calendar.getInstance();
  }
}
