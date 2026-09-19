package br.ufes.ct.ct_forum_backend.user;

import br.ufes.ct.ct_forum_backend.user.application.UserApplicationService;
import br.ufes.ct.ct_forum_backend.user.application.CreateUserCommand;
import br.ufes.ct.ct_forum_backend.JwtTestProperties;
import br.ufes.ct.ct_forum_backend.user.domain.Permission;
import br.ufes.ct.ct_forum_backend.user.domain.ResourceReference;
import br.ufes.ct.ct_forum_backend.user.domain.ResourceType;
import br.ufes.ct.ct_forum_backend.user.domain.Role;
import br.ufes.ct.ct_forum_backend.user.domain.UserAccount;
import br.ufes.ct.ct_forum_backend.user.persistence.UserAccountRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@Transactional
class UserApplicationServiceTests extends JwtTestProperties {

	@Autowired
	private UserApplicationService userService;

	@Autowired
	private UserAccountRepository userRepository;

	private UserAccount administrator;
	private UserAccount student;
	private ResourceReference subforum;

	@BeforeEach
	void setUp() {
		administrator = create("admin@example.edu", "admin", "Administrator");
		administrator.addRole(Role.ADMINISTRATOR);
		student = create("student@example.edu", "student", "Student");
		subforum = new ResourceReference(ResourceType.SUBFORUM, UUID.randomUUID());
		userRepository.save(administrator);
	}

	@Test
	void newUsersStartAsStudentsAndNeedAResourceGrantToPublish() {
		assertThat(student.getRoles()).containsExactly(Role.STUDENT);
		assertThat(userService.can(student.getId(), Permission.PUBLISH, subforum)).isFalse();

		userService.grantPermission(administrator.getId(), student.getId(), subforum, Permission.PUBLISH);

		assertThat(userService.can(student.getId(), Permission.PUBLISH, subforum)).isTrue();
	}

	@Test
	void moderatorsCanModerateEverySubforum() {
		UserAccount moderator = create("moderator@example.edu", "moderator", "Moderator");
		userService.assignRole(administrator.getId(), moderator.getId(), Role.MODERATOR);

		assertThat(userService.can(moderator.getId(), Permission.MODERATE, subforum)).isTrue();
	}

	@Test
	void revokedPermissionAndDeactivatedUsersAreDenied() {
		userService.grantPermission(administrator.getId(), student.getId(), subforum, Permission.PUBLISH);
		userService.revokePermission(administrator.getId(), student.getId(), subforum, Permission.PUBLISH);
		assertThat(userService.can(student.getId(), Permission.PUBLISH, subforum)).isFalse();

		student.deactivate();
		userRepository.save(student);
		assertThat(userService.can(student.getId(), Permission.PUBLISH, subforum)).isFalse();
	}

	private UserAccount create(String email, String username, String name) {
		return userService.create(new CreateUserCommand(
				email, username, name, null, null, null, "test-password"));
	}
}
