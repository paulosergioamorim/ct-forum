package br.ufes.ct.ct_forum_backend;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class TelemetryControllerTests extends JwtTestProperties {

	@Autowired
	private MockMvc mockMvc;

	@Test
	void telemetryEndpointReturnsSuccessfulDemonstration() throws Exception {
		mockMvc.perform(get("/api/telemetry"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("ok"))
				.andExpect(jsonPath("$.message").value("telemetry generated"));
	}

	@Test
	void telemetryEndpointCanGenerateAnErrorSignal() throws Exception {
		mockMvc.perform(get("/api/telemetry").param("simulateError", "true"))
				.andExpect(status().isInternalServerError())
				.andExpect(jsonPath("$.status").value("error"));
	}
}
