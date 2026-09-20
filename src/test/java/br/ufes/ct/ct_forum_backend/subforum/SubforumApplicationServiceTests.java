package br.ufes.ct.ct_forum_backend.subforum;

import br.ufes.ct.ct_forum_backend.JwtTestProperties;
import br.ufes.ct.ct_forum_backend.subforum.application.CreateSubforumCommand;
import br.ufes.ct.ct_forum_backend.subforum.application.SubforumApplicationService;
import br.ufes.ct.ct_forum_backend.subforum.application.SubforumAuthorizationService;
import br.ufes.ct.ct_forum_backend.subforum.application.SubforumView;
import br.ufes.ct.ct_forum_backend.subforum.domain.PublicationPolicy;
import br.ufes.ct.ct_forum_backend.user.application.CreateUserCommand;
import br.ufes.ct.ct_forum_backend.user.application.UserApplicationService;
import br.ufes.ct.ct_forum_backend.user.domain.Role;
import br.ufes.ct.ct_forum_backend.user.domain.UserAccount;
import br.ufes.ct.ct_forum_backend.user.persistence.UserAccountRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@Transactional
class SubforumApplicationServiceTests extends JwtTestProperties {

	@Autowired
	private SubforumApplicationService subforumService;

	@Autowired
	private SubforumAuthorizationService authorizationService;

	@Autowired
	private UserApplicationService userService;

	@Autowired
	private UserAccountRepository userRepository;

	private UserAccount administrator;
	private UserAccount professor;
	private UserAccount student;

	@BeforeEach
	void setUp() {
		administrator = create("admin@example.edu", "admin", "Administrator");
		administrator.addRole(Role.ADMINISTRATOR);
		userRepository.save(administrator);
		professor = create("professor@example.edu", "professor", "Professor");
		userService.assignRole(administrator.getId(), professor.getId(), Role.PROFESSOR);
		student = create("student@example.edu", "student", "Student");
	}

	@Test
	void professorCreatesSubforumAndBecomesItsOwner() {
		SubforumView subforum = createSubforum("programacao", PublicationPolicy.AUTHENTICATED);

		assertThat(subforum.id().version()).isEqualTo(7);
		assertThat(authorizationService.canManage(professor.getId(), subforum.id())).isTrue();
		assertThat(authorizationService.canPublish(student.getId(), subforum.id())).isTrue();
	}

	@Test
	void restrictedSubforumRequiresPublisherGrantAndRevocationTakesEffect() {
		SubforumView subforum = createSubforum("compiladores", PublicationPolicy.EXPLICIT_PERMISSION);

		assertThat(authorizationService.canPublish(student.getId(), subforum.id())).isFalse();

		subforumService.grantPublisher(professor.getId(), subforum.slug(), student.getId());
		assertThat(authorizationService.canPublish(student.getId(), subforum.id())).isTrue();

		subforumService.revokePublisher(professor.getId(), subforum.slug(), student.getId());
		assertThat(authorizationService.canPublish(student.getId(), subforum.id())).isFalse();
	}

	@Test
	void moderationIsScopedToTheAssignedSubforum() {
		SubforumView first = createSubforum("redes", PublicationPolicy.AUTHENTICATED);
		SubforumView second = createSubforum("banco-de-dados", PublicationPolicy.AUTHENTICATED);

		subforumService.grantModerator(professor.getId(), first.slug(), student.getId());

		assertThat(authorizationService.canModerate(student.getId(), first.id())).isTrue();
		assertThat(authorizationService.canModerate(student.getId(), second.id())).isFalse();
		assertThatThrownBy(() -> subforumService.grantModerator(student.getId(), first.slug(), professor.getId()))
				.isInstanceOf(AccessDeniedException.class);
	}

	@Test
	void banOverridesMembershipButNotPlatformAdministrator() {
		SubforumView subforum = createSubforum("engenharia", PublicationPolicy.EXPLICIT_PERMISSION);
		subforumService.grantPublisher(professor.getId(), subforum.slug(), student.getId());
		subforumService.ban(professor.getId(), subforum.slug(), student.getId(), "Violação das regras");

		assertThat(authorizationService.canPublish(student.getId(), subforum.id())).isFalse();
		assertThat(authorizationService.canPublish(administrator.getId(), subforum.id())).isTrue();

		subforumService.revokeBan(professor.getId(), subforum.slug(), student.getId());
		assertThat(authorizationService.canPublish(student.getId(), subforum.id())).isTrue();
	}

	private SubforumView createSubforum(String slug, PublicationPolicy publicationPolicy) {
		return subforumService.create(professor.getId(),
				new CreateSubforumCommand(slug, slug, null, publicationPolicy.name()));
	}

	private UserAccount create(String email, String username, String name) {
		return userService.create(new CreateUserCommand(
				email, username, name, null, null, null, "test-password"));
	}
}
