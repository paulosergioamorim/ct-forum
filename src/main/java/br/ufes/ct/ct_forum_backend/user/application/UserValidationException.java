package br.ufes.ct.ct_forum_backend.user.application;

public class UserValidationException extends RuntimeException {

	public UserValidationException(String message) {
		super(message);
	}
}
