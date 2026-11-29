package com.snx.takeaway.config;

import com.snx.takeaway.common.*;
import com.snx.takeaway.user.UserRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

@Component
public class AdminInitializer implements CommandLineRunner {
  private final String username, password;
  private final UserRepository users;
  private final SqliteTransactions tx;
  private final PasswordEncoder encoder;

  public AdminInitializer(
      UserRepository users,
      SqliteTransactions tx,
      PasswordEncoder encoder,
      SchemaInitializer schema,
      @Value("${app.bootstrap-username:}") String username,
      @Value("${app.bootstrap-password:}") String password) {
    this.users = users;
    this.tx = tx;
    this.encoder = encoder;
    this.username = username;
    this.password = password;
  }

  public void run(String... args) {
    if (username.isBlank() && password.isBlank()) return;
    if (username.length() < 4
        || username.length() > 32
        || password.length() < 6
        || password.length() > 32)
      throw new IllegalArgumentException("初始管理员用户名须为 4～32 字符，密码须为 6～32 字符");
    tx.run(
        () -> {
          if (users.byName(username) == null)
            users.insert(
                username, encoder.encode(password), "待完善", "ADMIN", System.currentTimeMillis());
        });
  }
}
