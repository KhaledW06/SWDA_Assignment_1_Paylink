package com.paylink.paylink_api;

import java.util.Map;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class HealthController {

  @GetMapping("/health")
  public ResponseEntity<Map<?, ?>> health() {
    Map<?, ?> body = Map.of("status", "UP");
    return ResponseEntity.ok(body);
  }
}