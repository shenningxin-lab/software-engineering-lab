package com.snx.takeaway.refund;

import com.snx.takeaway.auth.LoginPrincipal;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/orders")
public class RefundController {
  private final RefundService service;

  public RefundController(RefundService service) {
    this.service = service;
  }

  @PostMapping("/{no}/refund/retry")
  public Object retry(@AuthenticationPrincipal LoginPrincipal p, @PathVariable String no) {
    return service.retry(p, no);
  }
}
