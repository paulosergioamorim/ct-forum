package br.ufes.ct.ct_forum_backend.user;

import br.ufes.ct.ct_forum_backend.user.application.UserApplicationService;
import br.ufes.ct.ct_forum_backend.user.application.CreateUserCommand;
import br.ufes.ct.ct_forum_backend.user.domain.UserAccount;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class UserControllerTests {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private UserApplicationService userService;

	@Test
	void returnsPublicProfileWithoutCredentials() throws Exception {
		UserAccount user = userService.create(new CreateUserCommand(
				"ana@example.edu", "ana", "Ana Silva", null, "ela/dela", "Bio pública", "test-password"));

		mockMvc.perform(get("/api/users/{username}", user.getUsername()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.username").value("ana"))
				.andExpect(jsonPath("$.name").value("Ana Silva"))
				.andExpect(jsonPath("$.pronouns").value("ela/dela"))
				.andExpect(jsonPath("$.bio").value("Bio pública"))
				.andExpect(jsonPath("$.email").doesNotExist());
	}
}
