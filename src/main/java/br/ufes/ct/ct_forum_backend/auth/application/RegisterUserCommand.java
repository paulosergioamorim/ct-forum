package br.ufes.ct.ct_forum_backend.auth.application;

public record RegisterUserCommand(
		String email,
		String username,
		String name,
		String photoUrl,
		String pronouns,
		String bio,
		String password) {
}
