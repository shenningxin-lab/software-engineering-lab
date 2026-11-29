package com.snx.takeaway.reporting;

import com.snx.takeaway.auth.LoginPrincipal;
import java.util.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
public class ReportController {
  private final ReportService service;

  public ReportController(ReportService service) {
    this.service = service;
  }

  @GetMapping("/stats/overview")
  public Object overview(@AuthenticationPrincipal LoginPrincipal p) {
    return service.overview(p);
  }

  @GetMapping("/shops/{shop}/stats/turnover")
  public Object turnover(
      @AuthenticationPrincipal LoginPrincipal p,
      @PathVariable long shop,
      @RequestParam Map<String, String> q) {
    return service.turnover(p, shop, q);
  }

  @GetMapping("/logs")
  public Object logs(
      @AuthenticationPrincipal LoginPrincipal p, @RequestParam Map<String, String> q) {
    return service.logs(p, q);
  }
}
