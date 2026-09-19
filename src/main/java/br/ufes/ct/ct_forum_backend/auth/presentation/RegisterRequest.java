package br.ufes.ct.ct_forum_backend.auth.presentation;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RegisterRequest(
		@NotBlank @Email String email,
		@NotBlank @Size(min = 3, max = 30) String username,
		@NotBlank @Size(max = 120) String name,
		@Size(max = 2048) String photoUrl,
		@Size(max = 80) String pronouns,
		@Size(max = 500) String bio,
		@NotBlank @Size(min = 8) String password) {
}
