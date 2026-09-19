package br.ufes.ct.ct_forum_backend.auth.presentation;

import br.ufes.ct.ct_forum_backend.auth.application.AuthApplicationService;
import br.ufes.ct.ct_forum_backend.auth.application.LoginCommand;
import br.ufes.ct.ct_forum_backend.auth.application.RegisterUserCommand;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

	private final AuthApplicationService authService;

	public AuthController(AuthApplicationService authService) {
		this.authService = authService;
	}

	@PostMapping("/register")
	@ResponseStatus(HttpStatus.CREATED)
	public AuthResponse register(@Valid @RequestBody RegisterRequest request) {
		return AuthResponse.from(authService.register(new RegisterUserCommand(request.email(), request.username(),
				request.name(), request.photoUrl(), request.pronouns(), request.bio(), request.password())));
	}

	@PostMapping("/login")
	public AuthResponse login(@Valid @RequestBody LoginRequest request) {
		return AuthResponse.from(authService.login(new LoginCommand(request.email(), request.password())));
	}
}
