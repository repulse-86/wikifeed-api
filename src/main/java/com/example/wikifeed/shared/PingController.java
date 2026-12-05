package com.example.wikifeed.shared;

import java.util.Map;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * PingController
 */
@RestController
public class PingController {

	@GetMapping("/api/v1/ping")
	public ResponseEntity<?> ping() {
		return ResponseEntity.ok(Map.of("status", "ok"));
	}
}