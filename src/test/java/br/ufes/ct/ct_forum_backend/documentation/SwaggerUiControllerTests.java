package br.ufes.ct.ct_forum_backend.documentation;

import br.ufes.ct.ct_forum_backend.JwtTestProperties;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class SwaggerUiControllerTests extends JwtTestProperties {

	@Autowired
	private MockMvc mockMvc;

	@Test
	void redirectsSwaggerUiDirectoryToTheSpringdocIndex() throws Exception {
		mockMvc.perform(get("/swagger-ui/"))
				.andExpect(status().is3xxRedirection())
				.andExpect(redirectedUrl("/swagger-ui/index.html"));
	}

	@Test
	void servesTheSpringdocSwaggerUiIndexWithoutCredentials() throws Exception {
		mockMvc.perform(get("/swagger-ui/index.html"))
				.andExpect(status().isOk());
	}
}
