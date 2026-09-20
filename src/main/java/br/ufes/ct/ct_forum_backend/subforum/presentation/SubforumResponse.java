package br.ufes.ct.ct_forum_backend.subforum.presentation;

import br.ufes.ct.ct_forum_backend.subforum.application.SubforumView;

import java.util.UUID;

public record SubforumResponse(UUID id, String slug, String name, String description, String publicationPolicy) {

	static SubforumResponse from(SubforumView subforum) {
		return new SubforumResponse(subforum.id(), subforum.slug(), subforum.name(), subforum.description(),
				subforum.publicationPolicy());
	}
}
