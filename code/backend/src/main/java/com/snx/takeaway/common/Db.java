package com.snx.takeaway.common;

import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class Db {
  private final JdbcTemplate jdbc;

  public Db(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  public List<Map<String, Object>> list(String sql, Object... args) {
    return jdbc.queryForList(sql, args);
  }

  public Map<String, Object> one(String sql, Object... args) {
    var rows = list(sql, args);
    if (rows.isEmpty()) throw BusinessException.missing();
    return rows.getFirst();
  }

  public Map<String, Object> find(String sql, Object... args) {
    var rows = list(sql, args);
    return rows.isEmpty() ? null : rows.getFirst();
  }

  public int update(String sql, Object... args) {
    return jdbc.update(sql, args);
  }

  public long insert(String sql, Object... args) {
    jdbc.update(sql, args);
    return jdbc.queryForObject("SELECT last_insert_rowid()", Long.class);
  }

  public long count(String sql, Object... args) {
    return jdbc.queryForObject(sql, Long.class, args);
  }

  public long config(String key) {
    return Long.parseLong(
        one("SELECT config_value FROM system_configs WHERE config_key=?", key)
            .get("config_value")
            .toString());
  }

  public Map<String, Object> page(
      String select, String from, List<Object> args, Map<String, String> q, String order) {
    int limit = Inputs.limit(q), offset = Inputs.offset(q);
    long total = count("SELECT COUNT(*) " + from, args.toArray());
    var paged = new ArrayList<>(args);
    paged.add(limit);
    paged.add(offset);
    return Inputs.map(
        "items",
        list(select + " " + from + " ORDER BY " + order + " LIMIT ? OFFSET ?", paged.toArray()),
        "total",
        total,
        "limit",
        limit,
        "offset",
        offset);
  }

  public static long n(Map<String, ?> m, String k) {
    return ((Number) m.get(k)).longValue();
  }
}
