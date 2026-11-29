package com.snx.takeaway.refund;

public interface RefundGateway {
  boolean refund(String orderNo, long amountCents);
}
