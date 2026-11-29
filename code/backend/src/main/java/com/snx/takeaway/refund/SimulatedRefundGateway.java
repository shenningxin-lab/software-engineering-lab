package com.snx.takeaway.refund;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class SimulatedRefundGateway implements RefundGateway {
  private final boolean fail;

  public SimulatedRefundGateway(@Value("${app.refund-fail:false}") boolean fail) {
    this.fail = fail;
  }

  public boolean refund(String orderNo, long amountCents) {
    return !fail;
  }
}
