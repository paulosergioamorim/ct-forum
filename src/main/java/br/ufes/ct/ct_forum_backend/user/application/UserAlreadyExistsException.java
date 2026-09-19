package br.ufes.ct.ct_forum_backend.user.application;

public class UserAlreadyExistsException extends RuntimeException {

	private final String field;

	public UserAlreadyExistsException(String field) {
		this.field = field;
	}

	public String field() {
		return field;
	}
}
