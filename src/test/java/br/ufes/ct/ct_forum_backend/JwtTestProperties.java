package br.ufes.ct.ct_forum_backend;

import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.security.SecureRandom;
import java.util.Base64;

public abstract class JwtTestProperties {

	private static final String JWT_SECRET = generateSecret();

	@DynamicPropertySource
	static void jwtProperties(DynamicPropertyRegistry registry) {
		registry.add("app.auth.jwt.secret", () -> JWT_SECRET);
	}

	private static String generateSecret() {
		byte[] secret = new byte[32];
		new SecureRandom().nextBytes(secret);
		return Base64.getEncoder().encodeToString(secret);
	}
}
