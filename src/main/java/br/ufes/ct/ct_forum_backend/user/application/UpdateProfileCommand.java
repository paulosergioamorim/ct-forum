package br.ufes.ct.ct_forum_backend.user.application;

public record UpdateProfileCommand(
		ProfileField name,
		ProfileField photoUrl,
		ProfileField pronouns,
		ProfileField bio) {
}
