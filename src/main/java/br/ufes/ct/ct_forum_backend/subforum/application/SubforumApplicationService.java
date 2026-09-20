package br.ufes.ct.ct_forum_backend.subforum.application;

import br.ufes.ct.ct_forum_backend.subforum.domain.PublicationPolicy;
import br.ufes.ct.ct_forum_backend.subforum.domain.Subforum;
import br.ufes.ct.ct_forum_backend.subforum.domain.SubforumBan;
import br.ufes.ct.ct_forum_backend.subforum.domain.SubforumMembership;
import br.ufes.ct.ct_forum_backend.subforum.domain.SubforumMembershipRole;
import br.ufes.ct.ct_forum_backend.subforum.persistence.SubforumBanRepository;
import br.ufes.ct.ct_forum_backend.subforum.persistence.SubforumMembershipRepository;
import br.ufes.ct.ct_forum_backend.subforum.persistence.SubforumRepository;
import br.ufes.ct.ct_forum_backend.user.application.UserNotFoundException;
import br.ufes.ct.ct_forum_backend.user.domain.UserAccount;
import br.ufes.ct.ct_forum_backend.user.domain.UserStatus;
import br.ufes.ct.ct_forum_backend.user.persistence.UserAccountRepository;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;
import java.util.UUID;
import java.util.regex.Pattern;

@Service
public class SubforumApplicationService {

	private static final Pattern SLUG_PATTERN = Pattern.compile("[a-z0-9][a-z0-9-]{2,49}");

	private final SubforumRepository subforumRepository;
	private final SubforumMembershipRepository membershipRepository;
	private final SubforumBanRepository banRepository;
	private final UserAccountRepository userRepository;
	private final SubforumAuthorizationService authorizationService;

	public SubforumApplicationService(SubforumRepository subforumRepository,
			SubforumMembershipRepository membershipRepository, SubforumBanRepository banRepository,
			UserAccountRepository userRepository, SubforumAuthorizationService authorizationService) {
		this.subforumRepository = subforumRepository;
		this.membershipRepository = membershipRepository;
		this.banRepository = banRepository;
		this.userRepository = userRepository;
		this.authorizationService = authorizationService;
	}

	@Transactional
	public SubforumView create(UUID actorId, CreateSubforumCommand command) {
		UserAccount actor = getActiveUser(actorId);
		if (!authorizationService.canCreate(actorId)) {
			throw new AccessDeniedException("user cannot create subforums");
		}
		String slug = normalizeSlug(command.slug());
		if (subforumRepository.existsBySlug(slug)) {
			throw new SubforumAlreadyExistsException();
		}
		Subforum subforum = subforumRepository.save(new Subforum(slug,
				boundedRequired(command.name(), "name", 120),
				optionalText(command.description(), "description", 500),
				requiredPolicy(command.publicationPolicy()), actor));
		membershipRepository.save(new SubforumMembership(subforum, actor, SubforumMembershipRole.OWNER, actor));
		return view(subforum);
	}

	@Transactional(readOnly = true)
	public SubforumView findBySlug(String slug) {
		return view(getSubforum(slug));
	}

	@Transactional
	public SubforumView update(UUID actorId, String slug, UpdateSubforumCommand command) {
		Subforum subforum = getSubforum(slug);
		requireManager(actorId, subforum);
		subforum.update(boundedRequired(command.name(), "name", 120),
				optionalText(command.description(), "description", 500),
				requiredPolicy(command.publicationPolicy()));
		return view(subforum);
	}

	@Transactional
	public void grantPublisher(UUID actorId, String slug, UUID targetId) {
		Subforum subforum = getSubforum(slug);
		requireModerator(actorId, subforum);
		grantMembership(actorId, subforum, getActiveUser(targetId), SubforumMembershipRole.PUBLISHER);
	}

	@Transactional
	public void revokePublisher(UUID actorId, String slug, UUID targetId) {
		Subforum subforum = getSubforum(slug);
		requireModerator(actorId, subforum);
		revokeMembership(subforum, targetId, SubforumMembershipRole.PUBLISHER);
	}

	@Transactional
	public void grantModerator(UUID actorId, String slug, UUID targetId) {
		Subforum subforum = getSubforum(slug);
		requireManager(actorId, subforum);
		grantMembership(actorId, subforum, getActiveUser(targetId), SubforumMembershipRole.MODERATOR);
	}

	@Transactional
	public void revokeModerator(UUID actorId, String slug, UUID targetId) {
		Subforum subforum = getSubforum(slug);
		requireManager(actorId, subforum);
		revokeMembership(subforum, targetId, SubforumMembershipRole.MODERATOR);
	}

	@Transactional
	public void ban(UUID actorId, String slug, UUID targetId, String reason) {
		Subforum subforum = getSubforum(slug);
		requireModerator(actorId, subforum);
		UserAccount target = getActiveUser(targetId);
		if (target.getId().equals(actorId)) {
			throw new AccessDeniedException("user cannot ban themselves");
		}
		if (target.hasRole(br.ufes.ct.ct_forum_backend.user.domain.Role.ADMINISTRATOR)) {
			throw new AccessDeniedException("local bans do not apply to administrators");
		}
		if (authorizationService.isModeratorOrOwner(targetId, subforum.getId())
				&& !authorizationService.canManage(actorId, subforum.getId())) {
			throw new AccessDeniedException("only an owner can ban a moderator or owner");
		}
		String normalizedReason = optionalText(reason, "reason", 500);
		SubforumBan ban = banRepository.findBySubforum_IdAndUser_Id(subforum.getId(), targetId)
				.orElseGet(() -> new SubforumBan(subforum, target, getActiveUser(actorId),
						normalizedReason));
		if (!ban.isActive()) {
			ban.restore(getActiveUser(actorId), normalizedReason);
		}
		banRepository.save(ban);
	}

	@Transactional
	public void revokeBan(UUID actorId, String slug, UUID targetId) {
		Subforum subforum = getSubforum(slug);
		requireModerator(actorId, subforum);
		if (authorizationService.isModeratorOrOwner(targetId, subforum.getId())
				&& !authorizationService.canManage(actorId, subforum.getId())) {
			throw new AccessDeniedException("only an owner can manage a moderator or owner");
		}
		banRepository.findBySubforum_IdAndUser_Id(subforum.getId(), targetId)
				.ifPresent(SubforumBan::revoke);
	}

	private void grantMembership(UUID actorId, Subforum subforum, UserAccount target, SubforumMembershipRole role) {
		UserAccount actor = getActiveUser(actorId);
		SubforumMembership membership = membershipRepository
				.findBySubforum_IdAndUser_IdAndRole(subforum.getId(), target.getId(), role)
				.orElseGet(() -> new SubforumMembership(subforum, target, role, actor));
		if (!membership.isActive()) {
			membership.restore(actor);
		}
		membershipRepository.save(membership);
	}

	private void revokeMembership(Subforum subforum, UUID targetId, SubforumMembershipRole role) {
		membershipRepository.findBySubforum_IdAndUser_IdAndRole(subforum.getId(), targetId, role)
				.ifPresent(SubforumMembership::revoke);
	}

	private void requireModerator(UUID actorId, Subforum subforum) {
		if (!authorizationService.canModerate(actorId, subforum.getId())) {
			throw new AccessDeniedException("user cannot moderate this subforum");
		}
	}

	private void requireManager(UUID actorId, Subforum subforum) {
		if (!authorizationService.canManage(actorId, subforum.getId())) {
			throw new AccessDeniedException("user cannot manage this subforum");
		}
	}

	private UserAccount getActiveUser(UUID id) {
		UserAccount user = userRepository.findById(id).orElseThrow(UserNotFoundException::new);
		if (user.getStatus() != UserStatus.ACTIVE) {
			throw new AccessDeniedException("deactivated users cannot perform actions");
		}
		return user;
	}

	private static String normalizeSlug(String value) {
		String slug = boundedRequired(value, "slug", 50).toLowerCase(Locale.ROOT);
		if (!SLUG_PATTERN.matcher(slug).matches()) {
			throw new SubforumValidationException("slug", "INVALID_FORMAT");
		}
		return slug;
	}

	private static PublicationPolicy requiredPolicy(String value) {
		if (value == null || value.isBlank()) {
			throw new SubforumValidationException("publicationPolicy", "REQUIRED");
		}
		try {
			return PublicationPolicy.valueOf(value.trim().toUpperCase(Locale.ROOT));
		} catch (IllegalArgumentException exception) {
			throw new SubforumValidationException("publicationPolicy", "INVALID_VALUE");
		}
	}

	private Subforum getSubforum(String slug) {
		return subforumRepository.findBySlug(normalizeSlug(slug))
				.orElseThrow(SubforumNotFoundException::new);
	}

	private static SubforumView view(Subforum subforum) {
		return new SubforumView(subforum.getId(), subforum.getSlug(), subforum.getName(),
				subforum.getDescription(), subforum.getPublicationPolicy().name());
	}

	private static String boundedRequired(String value, String field, int maxLength) {
		if (value == null || value.isBlank()) {
			throw new SubforumValidationException(field, "REQUIRED");
		}
		String normalized = value.trim();
		if (normalized.length() > maxLength) {
			throw new SubforumValidationException(field, "TOO_LONG");
		}
		return normalized;
	}

	private static String optionalText(String value, String field, int maxLength) {
		if (value == null || value.isBlank()) {
			return null;
		}
		return boundedRequired(value, field, maxLength);
	}
}
