package br.ufes.ct.ct_forum_backend.auth.presentation;

import br.ufes.ct.ct_forum_backend.auth.application.AuthenticatedSession;

import java.time.Instant;

public record AuthResponse(String accessToken, String tokenType, Instant expiresAt, String username) {

	public static AuthResponse from(AuthenticatedSession session) {
		return new AuthResponse(session.accessToken(), "Bearer", session.expiresAt(), session.username());
	}
}
