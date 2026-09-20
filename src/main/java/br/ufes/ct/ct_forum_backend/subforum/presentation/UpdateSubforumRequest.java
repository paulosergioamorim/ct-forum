package br.ufes.ct.ct_forum_backend.subforum.presentation;

import br.ufes.ct.ct_forum_backend.subforum.application.UpdateSubforumCommand;

public record UpdateSubforumRequest(String name, String description, String publicationPolicy) {

	UpdateSubforumCommand toCommand() {
		return new UpdateSubforumCommand(name, description, publicationPolicy);
	}
}
