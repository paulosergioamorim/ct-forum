package br.ufes.ct.ct_forum_backend.user.presentation;

import br.ufes.ct.ct_forum_backend.user.application.UserProfile;

public record UserProfileResponse(
		String username,
		String name,
		String photoUrl,
		String pronouns,
		String bio) {

	public static UserProfileResponse from(UserProfile user) {
		return new UserProfileResponse(user.username(), user.name(), user.photoUrl(), user.pronouns(), user.bio());
	}
}
