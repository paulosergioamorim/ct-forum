package br.ufes.ct.ct_forum_backend.user.application;

public record ProfileField(boolean present, String value) {

	public static ProfileField omitted() {
		return new ProfileField(false, null);
	}

	public static ProfileField provided(String value) {
		return new ProfileField(true, value);
	}
}
