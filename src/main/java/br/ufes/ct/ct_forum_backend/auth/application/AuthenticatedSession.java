package br.ufes.ct.ct_forum_backend.auth.application;

import java.time.Instant;

public record AuthenticatedSession(String accessToken, Instant expiresAt, String username) {
}
