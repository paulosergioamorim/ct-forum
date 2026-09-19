package br.ufes.ct.ct_forum_backend.user.domain;

import java.util.Objects;
import java.util.UUID;

public record ResourceReference(ResourceType type, UUID id) {

	public ResourceReference {
		Objects.requireNonNull(type, "type must not be null");
		Objects.requireNonNull(id, "id must not be null");
	}
}
