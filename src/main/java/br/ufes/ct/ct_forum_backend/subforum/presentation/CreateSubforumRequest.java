package br.ufes.ct.ct_forum_backend.subforum.presentation;

import br.ufes.ct.ct_forum_backend.subforum.application.CreateSubforumCommand;

public record CreateSubforumRequest(String slug, String name, String description, String publicationPolicy) {

	CreateSubforumCommand toCommand() {
		return new CreateSubforumCommand(slug, name, description, publicationPolicy);
	}
}
