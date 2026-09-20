package br.ufes.ct.ct_forum_backend.subforum.presentation;

import br.ufes.ct.ct_forum_backend.subforum.application.SubforumApplicationService;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/subforums")
public class SubforumController {

	private final SubforumApplicationService subforumService;

	public SubforumController(SubforumApplicationService subforumService) {
		this.subforumService = subforumService;
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	public SubforumResponse create(@AuthenticationPrincipal Jwt jwt, @RequestBody CreateSubforumRequest request) {
		return SubforumResponse.from(subforumService.create(userId(jwt), request.toCommand()));
	}

	@GetMapping("/{slug}")
	public SubforumResponse findBySlug(@PathVariable String slug) {
		return SubforumResponse.from(subforumService.findBySlug(slug));
	}

	@PutMapping("/{slug}")
	public SubforumResponse update(@AuthenticationPrincipal Jwt jwt, @PathVariable String slug,
			@RequestBody UpdateSubforumRequest request) {
		return SubforumResponse.from(subforumService.update(userId(jwt), slug, request.toCommand()));
	}

	@PutMapping("/{slug}/publishers/{userId}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void grantPublisher(@AuthenticationPrincipal Jwt jwt, @PathVariable String slug,
			@PathVariable UUID userId) {
		subforumService.grantPublisher(userId(jwt), slug, userId);
	}

	@DeleteMapping("/{slug}/publishers/{userId}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void revokePublisher(@AuthenticationPrincipal Jwt jwt, @PathVariable String slug,
			@PathVariable UUID userId) {
		subforumService.revokePublisher(userId(jwt), slug, userId);
	}

	@PutMapping("/{slug}/moderators/{userId}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void grantModerator(@AuthenticationPrincipal Jwt jwt, @PathVariable String slug,
			@PathVariable UUID userId) {
		subforumService.grantModerator(userId(jwt), slug, userId);
	}

	@DeleteMapping("/{slug}/moderators/{userId}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void revokeModerator(@AuthenticationPrincipal Jwt jwt, @PathVariable String slug,
			@PathVariable UUID userId) {
		subforumService.revokeModerator(userId(jwt), slug, userId);
	}

	@PutMapping("/{slug}/bans/{userId}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void ban(@AuthenticationPrincipal Jwt jwt, @PathVariable String slug, @PathVariable UUID userId,
			@RequestBody(required = false) BanUserRequest request) {
		subforumService.ban(userId(jwt), slug, userId, request == null ? null : request.reason());
	}

	@DeleteMapping("/{slug}/bans/{userId}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void revokeBan(@AuthenticationPrincipal Jwt jwt, @PathVariable String slug, @PathVariable UUID userId) {
		subforumService.revokeBan(userId(jwt), slug, userId);
	}

	private static UUID userId(Jwt jwt) {
		return UUID.fromString(jwt.getSubject());
	}
}
