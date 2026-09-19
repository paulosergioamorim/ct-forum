package br.ufes.ct.ct_forum_backend.user.application;

public record CreateUserCommand(
		String email,
		String username,
		String name,
		String photoUrl,
		String pronouns,
		String bio,
		String rawPassword) {
}
