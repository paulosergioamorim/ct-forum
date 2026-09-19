package br.ufes.ct.ct_forum_backend.user.application;

public record UpdateProfileCommand(
		String name,
		String photoUrl,
		String pronouns,
		String bio) {
}
