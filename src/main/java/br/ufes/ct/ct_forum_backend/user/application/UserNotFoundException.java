package br.ufes.ct.ct_forum_backend.user.application;

import java.util.UUID;

public class UserNotFoundException extends RuntimeException {

	public UserNotFoundException(UUID id) {
		super("user not found: " + id);
	}
}
