package br.ufes.ct.ct_forum_backend.subforum.application;

import br.ufes.ct.ct_forum_backend.subforum.domain.PublicationPolicy;
import br.ufes.ct.ct_forum_backend.subforum.domain.Subforum;
import br.ufes.ct.ct_forum_backend.subforum.domain.SubforumMembershipRole;
import br.ufes.ct.ct_forum_backend.subforum.persistence.SubforumBanRepository;
import br.ufes.ct.ct_forum_backend.subforum.persistence.SubforumMembershipRepository;
import br.ufes.ct.ct_forum_backend.subforum.persistence.SubforumRepository;
import br.ufes.ct.ct_forum_backend.user.domain.Role;
import br.ufes.ct.ct_forum_backend.user.domain.UserAccount;
import br.ufes.ct.ct_forum_backend.user.domain.UserStatus;
import br.ufes.ct.ct_forum_backend.user.persistence.UserAccountRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
public class SubforumAuthorizationService {

	private final UserAccountRepository userRepository;
	private final SubforumRepository subforumRepository;
	private final SubforumMembershipRepository membershipRepository;
	private final SubforumBanRepository banRepository;

	public SubforumAuthorizationService(UserAccountRepository userRepository, SubforumRepository subforumRepository,
			SubforumMembershipRepository membershipRepository, SubforumBanRepository banRepository) {
		this.userRepository = userRepository;
		this.subforumRepository = subforumRepository;
		this.membershipRepository = membershipRepository;
		this.banRepository = banRepository;
	}

	@Transactional(readOnly = true)
	public boolean canCreate(UUID userId) {
		return activeUser(userId)
				.map(user -> user.hasRole(Role.ADMINISTRATOR) || user.hasRole(Role.PROFESSOR))
				.orElse(false);
	}

	@Transactional(readOnly = true)
	public boolean canPublish(UUID userId, UUID subforumId) {
		Subforum subforum = getSubforum(subforumId);
		UserAccount user = activeUser(userId).orElse(null);
		if (user == null) {
			return false;
		}
		if (user.hasRole(Role.ADMINISTRATOR)) {
			return true;
		}
		if (isBanned(subforum.getId(), userId)) {
			return false;
		}
		if (hasMembership(subforum.getId(), userId, SubforumMembershipRole.OWNER)
				|| hasMembership(subforum.getId(), userId, SubforumMembershipRole.MODERATOR)
				|| hasMembership(subforum.getId(), userId, SubforumMembershipRole.PUBLISHER)) {
			return true;
		}
		return subforum.getPublicationPolicy() == PublicationPolicy.AUTHENTICATED;
	}

	@Transactional(readOnly = true)
	public boolean canModerate(UUID userId, UUID subforumId) {
		Subforum subforum = getSubforum(subforumId);
		UserAccount user = activeUser(userId).orElse(null);
		if (user == null) {
			return false;
		}
		if (user.hasRole(Role.ADMINISTRATOR)) {
			return true;
		}
		return !isBanned(subforum.getId(), userId)
				&& (hasMembership(subforum.getId(), userId, SubforumMembershipRole.OWNER)
						|| hasMembership(subforum.getId(), userId, SubforumMembershipRole.MODERATOR));
	}

	@Transactional(readOnly = true)
	public boolean canManage(UUID userId, UUID subforumId) {
		Subforum subforum = getSubforum(subforumId);
		UserAccount user = activeUser(userId).orElse(null);
		if (user == null) {
			return false;
		}
		return user.hasRole(Role.ADMINISTRATOR)
				|| (!isBanned(subforum.getId(), userId)
						&& hasMembership(subforum.getId(), userId, SubforumMembershipRole.OWNER));
	}

	@Transactional(readOnly = true)
	public boolean isModeratorOrOwner(UUID userId, UUID subforumId) {
		return hasMembership(subforumId, userId, SubforumMembershipRole.OWNER)
				|| hasMembership(subforumId, userId, SubforumMembershipRole.MODERATOR);
	}

	private boolean hasMembership(UUID subforumId, UUID userId, SubforumMembershipRole role) {
		return membershipRepository.findBySubforum_IdAndUser_IdAndRole(subforumId, userId, role)
				.map(membership -> membership.isActive())
				.orElse(false);
	}

	private boolean isBanned(UUID subforumId, UUID userId) {
		return banRepository.findBySubforum_IdAndUser_Id(subforumId, userId)
				.map(ban -> ban.isActive())
				.orElse(false);
	}

	private java.util.Optional<UserAccount> activeUser(UUID userId) {
		return userRepository.findById(userId)
				.filter(user -> user.getStatus() == UserStatus.ACTIVE);
	}

	private Subforum getSubforum(UUID id) {
		return subforumRepository.findById(id).orElseThrow(SubforumNotFoundException::new);
	}
}
