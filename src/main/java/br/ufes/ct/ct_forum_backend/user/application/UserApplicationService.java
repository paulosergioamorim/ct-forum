package br.ufes.ct.ct_forum_backend.user.application;

import br.ufes.ct.ct_forum_backend.user.domain.Permission;
import br.ufes.ct.ct_forum_backend.user.domain.ResourceReference;
import br.ufes.ct.ct_forum_backend.user.domain.Role;
import br.ufes.ct.ct_forum_backend.user.domain.UserAccount;
import br.ufes.ct.ct_forum_backend.user.domain.UserCredential;
import br.ufes.ct.ct_forum_backend.user.domain.UserResourcePermission;
import br.ufes.ct.ct_forum_backend.user.domain.UserStatus;
import br.ufes.ct.ct_forum_backend.user.persistence.UserAccountRepository;
import br.ufes.ct.ct_forum_backend.user.persistence.UserResourcePermissionRepository;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.net.URI;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;

@Service
public class UserApplicationService {

	private static final Pattern USERNAME_PATTERN = Pattern.compile("[a-z0-9][a-z0-9_.-]{2,29}");

	private final UserAccountRepository userRepository;
	private final UserResourcePermissionRepository permissionRepository;
	private final PasswordEncoder passwordEncoder;

	public UserApplicationService(UserAccountRepository userRepository,
			UserResourcePermissionRepository permissionRepository,
			PasswordEncoder passwordEncoder) {
		this.userRepository = userRepository;
		this.permissionRepository = permissionRepository;
		this.passwordEncoder = passwordEncoder;
	}

	@Transactional
	public UserAccount create(CreateUserCommand command) {
		String email = normalizeEmail(command.email());
		String username = normalizeUsername(command.username());
		String name = boundedRequired(command.name(), "name", 120);
		String rawPassword = requiredText(command.rawPassword(), "rawPassword");
		if (rawPassword.length() < 8) {
			throw new UserValidationException("rawPassword", "TOO_SHORT");
		}

		if (userRepository.existsByEmail(email)) {
			throw new UserAlreadyExistsException("email");
		}
		if (userRepository.existsByUsername(username)) {
			throw new UserAlreadyExistsException("username");
		}

		UserAccount user = new UserAccount(email, username, name,
			normalizePhotoUrl(command.photoUrl()), optionalText(command.pronouns(), "pronouns", 80),
			optionalText(command.bio(), "bio", 500));
		userRepository.save(user);
		new UserCredential(user, passwordEncoder.encode(rawPassword));
		return userRepository.save(user);
	}

	@Transactional(readOnly = true)
	public Optional<UserProfile> findPublicByUsername(String username) {
		return userRepository.findByUsernameAndStatus(normalizeUsername(username), UserStatus.ACTIVE)
				.map(UserProfile::from);
	}

	@Transactional
	public UserProfile updateProfile(UUID actorId, UUID targetId, UpdateProfileCommand command) {
		UserAccount actor = getActiveUser(actorId);
		UserAccount target = getUser(targetId);
		if (!actorId.equals(targetId) && !actor.hasRole(Role.ADMINISTRATOR)) {
			throw new AccessDeniedException("only the user or an administrator can update this profile");
		}
		target.updateProfile(
				command.name().present() ? boundedRequired(command.name().value(), "name", 120) : target.getName(),
				command.photoUrl().present() ? normalizePhotoUrl(command.photoUrl().value()) : target.getPhotoUrl(),
				command.pronouns().present() ? optionalText(command.pronouns().value(), "pronouns", 80) : target.getPronouns(),
				command.bio().present() ? optionalText(command.bio().value(), "bio", 500) : target.getBio());
		return UserProfile.from(target);
	}

	@Transactional
	public void assignRole(UUID actorId, UUID targetId, Role role) {
		Objects.requireNonNull(role, "role must not be null");
		UserAccount actor = getActiveUser(actorId);
		if (!actor.hasRole(Role.ADMINISTRATOR)
				&& (!actor.hasRole(Role.MODERATOR) || role == Role.ADMINISTRATOR)) {
			throw new AccessDeniedException("actor cannot assign this role");
		}
		getUser(targetId).addRole(role);
	}

	@Transactional
	public UserResourcePermission grantPermission(UUID actorId, UUID targetId,
			ResourceReference resource, Permission permission) {
		UserAccount actor = requireManager(actorId);
		UserAccount target = getUser(targetId);
		UserResourcePermission grant = permissionRepository
				.findByUser_IdAndResourceTypeAndResourceIdAndPermission(
						targetId, resource.type(), resource.id(), permission)
				.orElseGet(() -> new UserResourcePermission(target, resource, permission, actor));
		if (!grant.isActive()) {
			grant.restore(actor);
		}
		return permissionRepository.save(grant);
	}

	@Transactional
	public void revokePermission(UUID actorId, UUID targetId,
			ResourceReference resource, Permission permission) {
		requireManager(actorId);
		permissionRepository.findByUser_IdAndResourceTypeAndResourceIdAndPermission(
				targetId, resource.type(), resource.id(), permission)
				.ifPresent(UserResourcePermission::revoke);
	}

	@Transactional(readOnly = true)
	public boolean can(UUID userId, Permission permission, ResourceReference resource) {
		Optional<UserAccount> user = userRepository.findById(userId);
		if (user.isEmpty() || user.get().getStatus() != UserStatus.ACTIVE) {
			return false;
		}
		UserAccount account = user.get();
		if (account.hasRole(Role.ADMINISTRATOR)
				|| (permission == Permission.MODERATE && account.hasRole(Role.MODERATOR))) {
			return true;
		}
		return permissionRepository.findByUser_IdAndResourceTypeAndResourceIdAndPermission(
				userId, resource.type(), resource.id(), permission)
				.map(UserResourcePermission::isActive)
				.orElse(false);
	}

	private UserAccount requireManager(UUID actorId) {
		UserAccount actor = getActiveUser(actorId);
		if (!actor.hasRole(Role.ADMINISTRATOR) && !actor.hasRole(Role.MODERATOR)) {
			throw new AccessDeniedException("actor cannot manage resource permissions");
		}
		return actor;
	}

	private UserAccount getActiveUser(UUID id) {
		UserAccount user = getUser(id);
		if (user.getStatus() != UserStatus.ACTIVE) {
			throw new AccessDeniedException("deactivated users cannot perform actions");
		}
		return user;
	}

	private UserAccount getUser(UUID id) {
		return userRepository.findById(id)
				.orElseThrow(UserNotFoundException::new);
	}

	private static String normalizeEmail(String value) {
		String email = requiredText(value, "email").toLowerCase(Locale.ROOT);
		if (!email.matches("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")) {
			throw new UserValidationException("email", "INVALID_FORMAT");
		}
		return email;
	}

	private static String normalizeUsername(String value) {
		String username = requiredText(value, "username").toLowerCase(Locale.ROOT);
		if (!USERNAME_PATTERN.matcher(username).matches()) {
			throw new UserValidationException("username", "INVALID_FORMAT");
		}
		return username;
	}

	private static String requiredText(String value, String field) {
		if (value == null || value.isBlank()) {
			throw new UserValidationException(field, "REQUIRED");
		}
		return value.trim();
	}

	private static String boundedRequired(String value, String field, int maxLength) {
		String normalized = requiredText(value, field);
		if (normalized.length() > maxLength) {
			throw new UserValidationException(field, "TOO_LONG");
		}
		return normalized;
	}

	private static String optionalText(String value, String field, int maxLength) {
		if (value == null || value.isBlank()) {
			return null;
		}
		return boundedRequired(value, field, maxLength);
	}

	private static String normalizePhotoUrl(String value) {
		String photoUrl = optionalText(value, "photoUrl", 2048);
		if (photoUrl == null) {
			return null;
		}
		try {
			String scheme = URI.create(photoUrl).getScheme();
			if (!"http".equalsIgnoreCase(scheme) && !"https".equalsIgnoreCase(scheme)) {
				throw new UserValidationException("photoUrl", "INVALID_FORMAT");
			}
		} catch (IllegalArgumentException exception) {
			throw new UserValidationException("photoUrl", "INVALID_FORMAT");
		}
		return photoUrl;
	}

}
