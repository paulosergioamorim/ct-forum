package br.ufes.ct.ct_forum_backend.user.application;

import br.ufes.ct.ct_forum_backend.user.domain.UserAccount;

public record UserProfile(
		String username,
		String name,
		String photoUrl,
		String pronouns,
		String bio) {

	public static UserProfile from(UserAccount user) {
		return new UserProfile(user.getUsername(), user.getName(), user.getPhotoUrl(), user.getPronouns(), user.getBio());
	}
}
