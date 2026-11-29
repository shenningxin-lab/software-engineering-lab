package com.snx.takeaway.config;

import com.snx.takeaway.auth.TokenAuthenticationFilter;
import org.springframework.context.annotation.*;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

@Configuration
public class SecurityConfig {
  @Bean
  public PasswordEncoder passwordEncoder() {
    return new BCryptPasswordEncoder(10);
  }

  @Bean
  public SecurityFilterChain security(HttpSecurity http, TokenAuthenticationFilter filter)
      throws Exception {
    return http.csrf(c -> c.disable())
        .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
        .authorizeHttpRequests(a -> a.anyRequest().permitAll())
        .addFilterBefore(filter, UsernamePasswordAuthenticationFilter.class)
        .build();
  }

  @Bean
  public org.springframework.boot.web.servlet.FilterRegistrationBean<TokenAuthenticationFilter>
      disableDuplicate(TokenAuthenticationFilter filter) {
    var bean = new org.springframework.boot.web.servlet.FilterRegistrationBean<>(filter);
    bean.setEnabled(false);
    return bean;
  }
}
