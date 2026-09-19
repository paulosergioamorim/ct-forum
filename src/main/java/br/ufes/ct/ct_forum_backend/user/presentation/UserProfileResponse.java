package br.ufes.ct.ct_forum_backend.user.presentation;

import br.ufes.ct.ct_forum_backend.user.domain.UserAccount;

public record UserProfileResponse(
		String username,
		String name,
		String photoUrl,
		String pronouns,
		String bio) {

	public static UserProfileResponse from(UserAccount user) {
		return new UserProfileResponse(user.getUsername(), user.getName(), user.getPhotoUrl(),
				user.getPronouns(), user.getBio());
	}
}
