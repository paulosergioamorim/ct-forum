package br.ufes.ct.ct_forum_backend.auth;

import br.ufes.ct.ct_forum_backend.JwtTestProperties;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.containsString;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AuthControllerTests extends JwtTestProperties {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private JwtDecoder jwtDecoder;

	private static final Pattern ACCESS_TOKEN = Pattern.compile("\\\"accessToken\\\"\\s*:\\s*\\\"([^\\\"]+)\\\"");

	@Test
	void registersLogsInAndUpdatesTheAuthenticatedProfile() throws Exception {
		String token = register("bia@example.edu", "bia", "Beatriz Lima");
		Jwt jwt = jwtDecoder.decode(token);
		assertThat(jwt.getSubject()).isNotBlank();
		assertThat(jwt.getClaimAsString("username")).isEqualTo("bia");
		assertThat(jwt.getClaimAsStringList("roles")).containsExactly("STUDENT");

		mockMvc.perform(patch("/api/users/me")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{
						  "photoUrl": "https://example.edu/bia.png",
						  "bio": "Perfil atualizado"
						}
						"""))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.name").value("Beatriz Lima"))
				.andExpect(jsonPath("$.photoUrl").value("https://example.edu/bia.png"))
				.andExpect(jsonPath("$.bio").value("Perfil atualizado"));

		mockMvc.perform(get("/api/users/bia"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.bio").value("Perfil atualizado"));

		mockMvc.perform(post("/api/auth/login")
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"email\":\"bia@example.edu\",\"password\":\"secure-password\"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.tokenType").value("Bearer"));
	}

	@Test
	void rejectsInvalidCredentialsAndUnauthenticatedProfileUpdates() throws Exception {
		String token = register("ana@example.edu", "ana", "Ana Silva");

		mockMvc.perform(post("/api/auth/login")
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"email\":\"ana@example.edu\",\"password\":\"wrong-password\"}"))
				.andExpect(status().isUnauthorized())
				.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
				.andExpect(jsonPath("$.code").value("AUTHENTICATION_FAILED"))
				.andExpect(jsonPath("$.detail").value("The request could not be authenticated."))
				.andExpect(jsonPath("$.message").doesNotExist())
				.andExpect(jsonPath("$.exception").doesNotExist())
				.andExpect(content().string(not(containsString("wrong-password"))));

		mockMvc.perform(patch("/api/users/me")
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"bio\":\"não autorizado\"}"))
				.andExpect(status().isUnauthorized())
				.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
				.andExpect(jsonPath("$.code").value("AUTHENTICATION_FAILED"))
				.andExpect(jsonPath("$.message").doesNotExist())
				.andExpect(jsonPath("$.exception").doesNotExist());

		mockMvc.perform(patch("/api/users/me")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"photoUrl\":\"ftp://example.edu/ana.png\"}"))
				.andExpect(status().isBadRequest())
				.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
				.andExpect(jsonPath("$.code").value("INVALID_REQUEST"))
				.andExpect(jsonPath("$.errors[0].field").value("photoUrl"))
				.andExpect(jsonPath("$.errors[0].code").value("INVALID_FORMAT"))
				.andExpect(content().string(not(containsString("ftp://example.edu/ana.png"))));

		mockMvc.perform(post("/api/auth/register")
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{
						  "email": "ana@example.edu",
						  "username": "another-ana",
						  "name": "Outra Ana",
						  "password": "secure-password"
						}
						"""))
				.andExpect(status().isConflict())
				.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
				.andExpect(jsonPath("$.code").value("ACCOUNT_REGISTRATION_FAILED"))
				.andExpect(jsonPath("$.detail").value("The account could not be registered."))
				.andExpect(jsonPath("$.errors").doesNotExist())
				.andExpect(content().string(not(containsString("ana@example.edu"))));
	}

	private String register(String email, String username, String name) throws Exception {
		String response = mockMvc.perform(post("/api/auth/register")
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{
						  "email": "%s",
						  "username": "%s",
						  "name": "%s",
						  "pronouns": "ela/dela",
						  "password": "secure-password"
						}
						""".formatted(email, username, name)))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.tokenType").value("Bearer"))
				.andReturn().getResponse().getContentAsString();
		Matcher matcher = ACCESS_TOKEN.matcher(response);
		assertThat(matcher.find()).isTrue();
		return matcher.group(1);
	}
}
