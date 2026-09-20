package br.ufes.ct.ct_forum_backend.observability.presentation;

import io.micrometer.observation.Observation;
import io.micrometer.observation.ObservationRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/telemetry")
public class TelemetryController {

	private static final Logger LOGGER = LoggerFactory.getLogger(TelemetryController.class);

	private final ObservationRegistry observationRegistry;

	public TelemetryController(ObservationRegistry observationRegistry) {
		this.observationRegistry = observationRegistry;
	}

	@GetMapping
	public ResponseEntity<Map<String, String>> telemetry(
			@RequestParam(defaultValue = "false") boolean simulateError) {
		Observation observation = Observation.createNotStarted("demo.telemetry", observationRegistry);
		return observation.observe(() -> {
			LOGGER.info("Starting telemetry demonstration");
			if (simulateError) {
				LOGGER.warn("Telemetry demonstration requested an error");
				observation.error(new IllegalStateException("Simulated telemetry error"));
				return ResponseEntity.internalServerError()
						.body(Map.of("status", "error", "message", "telemetry error simulated"));
			}
			LOGGER.info("Finished telemetry demonstration successfully");
			return ResponseEntity.ok(Map.of("status", "ok", "message", "telemetry generated"));
		});
	}
}
