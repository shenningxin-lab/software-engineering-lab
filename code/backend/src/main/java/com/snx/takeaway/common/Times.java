package com.snx.takeaway.common;

import java.time.*;

public final class Times {
  public static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");

  public static String iso(Object millis) {
    return millis == null
        ? null
        : Instant.ofEpochMilli(((Number) millis).longValue())
            .atZone(ZONE)
            .toOffsetDateTime()
            .toString();
  }

  public static long date(String value, boolean end) {
    try {
      var day = LocalDate.parse(value);
      return (end ? day.plusDays(1) : day).atStartOfDay(ZONE).toInstant().toEpochMilli();
    } catch (Exception e) {
      throw BusinessException.bad("日期格式为 yyyy-MM-dd");
    }
  }

  public static long instant(String value) {
    try {
      return OffsetDateTime.parse(value).toInstant().toEpochMilli();
    } catch (Exception e) {
      throw BusinessException.bad("时间须为带时区的 ISO 8601 格式");
    }
  }
}
