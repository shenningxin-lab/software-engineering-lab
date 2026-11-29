package com.snx.takeaway.reporting;

import com.snx.takeaway.auth.LoginPrincipal;
import com.snx.takeaway.common.*;
import java.time.*;
import java.util.*;
import org.springframework.stereotype.Service;

@Service
public class ReportService {
  private final ReportRepository repo;
  private final java.time.Clock clock;

  public ReportService(ReportRepository repo, java.time.Clock clock) {
    this.repo = repo;
    this.clock = clock;
  }

  public Object overview(LoginPrincipal p) {
    p.require("ADMIN");
    return repo.overview();
  }

  public Object logs(LoginPrincipal p, Map<String, String> q) {
    p.require("ADMIN");
    return repo.logs(q);
  }

  public Object turnover(LoginPrincipal p, long shop, Map<String, String> q) {
    p.shop(shop);
    String today = LocalDate.now(clock.withZone(Times.ZONE)).toString();
    String start = q.getOrDefault("startTime", today),
        end = q.getOrDefault("endTime", today),
        granularity = Inputs.choice(q.getOrDefault("granularity", "DAY"), "DAY", "MONTH");
    long a = Times.date(start, false), b = Times.date(end, true);
    if (a >= b || b - a > 3660L * 86400000) throw BusinessException.bad("日期范围不正确或超过十年");
    var completed = repo.completed(shop, a, b);
    var refund = repo.refunds(shop, a, b);
    Map<String, long[]> grouped = new TreeMap<>();
    for (var row : repo.finished(shop, a, b)) {
      var day = Instant.ofEpochMilli(Db.n(row, "finish_time")).atZone(Times.ZONE).toLocalDate();
      String period = granularity.equals("DAY") ? day.toString() : YearMonth.from(day).toString();
      var totals = grouped.computeIfAbsent(period, k -> new long[2]);
      totals[0] += Db.n(row, "amount_due_cents");
      totals[1]++;
    }
    var points =
        grouped.entrySet().stream()
            .map(
                e ->
                    Inputs.map(
                        "period",
                        e.getKey(),
                        "amount",
                        Money.yuan(e.getValue()[0]),
                        "orderCount",
                        e.getValue()[1]))
            .toList();
    return Inputs.map(
        "startTime",
        start,
        "endTime",
        end,
        "granularity",
        granularity,
        "totalAmount",
        Money.yuan(completed.get("amount")),
        "orderCount",
        completed.get("count"),
        "refundAmount",
        Money.yuan(refund.get("amount")),
        "refundCount",
        refund.get("count"),
        "breakdown",
        points);
  }
}
