package br.ufes.ct.ct_forum_backend.user.application;

public class UserValidationException extends RuntimeException {

	private final String field;
	private final String code;

	public UserValidationException(String field, String code) {
		this.field = field;
		this.code = code;
	}

	public String field() {
		return field;
	}

	public String code() {
		return code;
	}
}
