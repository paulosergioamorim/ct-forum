package br.ufes.ct.ct_forum_backend.user.presentation;

import br.ufes.ct.ct_forum_backend.user.application.UserApplicationService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/users")
public class UserController {

	private final UserApplicationService userService;

	public UserController(UserApplicationService userService) {
		this.userService = userService;
	}

	@GetMapping("/{username}")
	public ResponseEntity<UserProfileResponse> findByUsername(@PathVariable String username) {
		return userService.findPublicByUsername(username)
				.map(UserProfileResponse::from)
				.map(ResponseEntity::ok)
				.orElseGet(() -> ResponseEntity.notFound().build());
	}

	@PatchMapping("/me")
	public UserProfileResponse updateOwnProfile(@AuthenticationPrincipal Jwt jwt,
			@RequestBody UpdateProfileRequest request) {
		UUID userId = UUID.fromString(jwt.getSubject());
		return UserProfileResponse.from(userService.updateProfile(userId, userId, request.toCommand()));
	}
}
