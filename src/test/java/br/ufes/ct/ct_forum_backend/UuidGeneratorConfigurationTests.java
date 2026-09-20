package br.ufes.ct.ct_forum_backend;

import br.ufes.ct.ct_forum_backend.subforum.domain.Subforum;
import br.ufes.ct.ct_forum_backend.subforum.domain.SubforumBan;
import br.ufes.ct.ct_forum_backend.subforum.domain.SubforumMembership;
import br.ufes.ct.ct_forum_backend.user.domain.UserAccount;
import br.ufes.ct.ct_forum_backend.user.domain.UserCredential;
import org.hibernate.annotations.UuidGenerator;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;

import static org.assertj.core.api.Assertions.assertThat;

class UuidGeneratorConfigurationTests {

	@Test
	void allEntityIdsUseTheHibernateUuidVersion7Generator() throws Exception {
		assertUuidVersion7(UserAccount.class);
		assertUuidVersion7(UserCredential.class);
		assertUuidVersion7(Subforum.class);
		assertUuidVersion7(SubforumMembership.class);
		assertUuidVersion7(SubforumBan.class);
	}

	private void assertUuidVersion7(Class<?> entityType) throws NoSuchFieldException {
		Field id = entityType.getDeclaredField("id");
		UuidGenerator generator = id.getAnnotation(UuidGenerator.class);

		assertThat(generator).isNotNull();
		assertThat(generator.style()).isEqualTo(UuidGenerator.Style.VERSION_7);
	}
}
