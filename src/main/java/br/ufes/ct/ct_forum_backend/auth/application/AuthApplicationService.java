package br.ufes.ct.ct_forum_backend.auth.application;

import br.ufes.ct.ct_forum_backend.user.application.CreateUserCommand;
import br.ufes.ct.ct_forum_backend.user.application.UserApplicationService;
import br.ufes.ct.ct_forum_backend.user.domain.UserAccount;
import br.ufes.ct.ct_forum_backend.user.domain.UserStatus;
import br.ufes.ct.ct_forum_backend.user.persistence.UserAccountRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.Locale;

@Service
public class AuthApplicationService {

	private final UserApplicationService userService;
	private final UserAccountRepository userRepository;
	private final PasswordEncoder passwordEncoder;
	private final JwtEncoder jwtEncoder;
	private final String issuer;
	private final Duration accessTokenTtl;

	public AuthApplicationService(UserApplicationService userService,
			UserAccountRepository userRepository,
			PasswordEncoder passwordEncoder,
			JwtEncoder jwtEncoder,
			@Value("${app.auth.jwt.issuer}") String issuer,
			@Value("${app.auth.jwt.access-token-ttl}") Duration accessTokenTtl) {
		this.userService = userService;
		this.userRepository = userRepository;
		this.passwordEncoder = passwordEncoder;
		this.jwtEncoder = jwtEncoder;
		this.issuer = issuer;
		this.accessTokenTtl = accessTokenTtl;
	}

	@Transactional
	public AuthenticatedSession register(RegisterUserCommand command) {
		UserAccount user = userService.create(new CreateUserCommand(command.email(), command.username(),
				command.name(), command.photoUrl(), command.pronouns(), command.bio(), command.password()));
		return issueToken(user);
	}

	@Transactional(readOnly = true)
	public AuthenticatedSession login(LoginCommand command) {
		String email = normalizeEmail(command.email());
		UserAccount user = userRepository.findByEmailAndStatus(email, UserStatus.ACTIVE)
				.orElseThrow(InvalidCredentialsException::new);
		if (command.password() == null || !passwordEncoder.matches(command.password(), user.getCredential().getPasswordHash())) {
			throw new InvalidCredentialsException();
		}
		return issueToken(user);
	}

	private AuthenticatedSession issueToken(UserAccount user) {
		Instant issuedAt = Instant.now();
		Instant expiresAt = issuedAt.plus(accessTokenTtl);
		JwtClaimsSet claims = JwtClaimsSet.builder()
				.issuer(issuer)
				.subject(user.getId().toString())
				.issuedAt(issuedAt)
				.expiresAt(expiresAt)
				.claim("username", user.getUsername())
				.claim("roles", user.getRoles().stream().map(Enum::name).toList())
				.build();
		JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).type("JWT").build();
		String token = jwtEncoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
		return new AuthenticatedSession(token, expiresAt, user.getUsername());
	}

	private static String normalizeEmail(String email) {
		if (email == null || email.isBlank()) {
			throw new InvalidCredentialsException();
		}
		return email.trim().toLowerCase(Locale.ROOT);
	}
}
