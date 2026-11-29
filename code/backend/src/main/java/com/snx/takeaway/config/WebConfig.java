package com.snx.takeaway.config;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class WebConfig {
  @GetMapping({
    "/login",
    "/register",
    "/customer/{page}",
    "/customer/menu/{id}",
    "/merchant/{page}",
    "/courier/{page}",
    "/admin/{page}"
  })
  public String app() {
    return "forward:/index.html";
  }
}
