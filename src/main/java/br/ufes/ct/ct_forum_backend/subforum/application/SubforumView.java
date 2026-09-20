package br.ufes.ct.ct_forum_backend.subforum.application;

import java.util.UUID;

public record SubforumView(UUID id, String slug, String name, String description, String publicationPolicy) {
}
