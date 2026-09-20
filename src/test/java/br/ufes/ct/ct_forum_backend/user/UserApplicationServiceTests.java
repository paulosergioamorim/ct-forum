package br.ufes.ct.ct_forum_backend.user;

import br.ufes.ct.ct_forum_backend.user.application.UserApplicationService;
import br.ufes.ct.ct_forum_backend.user.application.CreateUserCommand;
import br.ufes.ct.ct_forum_backend.JwtTestProperties;
import br.ufes.ct.ct_forum_backend.user.domain.Role;
import br.ufes.ct.ct_forum_backend.user.domain.UserAccount;
import br.ufes.ct.ct_forum_backend.user.persistence.UserAccountRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@Transactional
class UserApplicationServiceTests extends JwtTestProperties {

	@Autowired
	private UserApplicationService userService;

	@Autowired
	private UserAccountRepository userRepository;

	private UserAccount administrator;
	private UserAccount student;

	@BeforeEach
	void setUp() {
		administrator = create("admin@example.edu", "admin", "Administrator");
		administrator.addRole(Role.ADMINISTRATOR);
		student = create("student@example.edu", "student", "Student");
		userRepository.save(administrator);
	}

	@Test
	void newUsersStartAsStudents() {
		assertThat(student.getRoles()).containsExactly(Role.STUDENT);
	}

	@Test
	void generatedUserAndCredentialIdsUseUuidVersion7() {
		assertThat(student.getId().version()).isEqualTo(7);
		assertThat(student.getCredential().getId().version()).isEqualTo(7);
	}

	@Test
	void onlyAdministratorsCanAssignGlobalRoles() {
		assertThatThrownBy(() -> userService.assignRole(student.getId(), student.getId(), Role.PROFESSOR))
				.isInstanceOf(AccessDeniedException.class);

		userService.assignRole(administrator.getId(), student.getId(), Role.PROFESSOR);

		assertThat(student.getRoles()).contains(Role.STUDENT, Role.PROFESSOR);
	}

	private UserAccount create(String email, String username, String name) {
		return userService.create(new CreateUserCommand(
				email, username, name, null, null, null, "test-password"));
	}
}
