package br.ufes.ct.ct_forum_backend.subforum.application;

public record CreateSubforumCommand(String slug, String name, String description, String publicationPolicy) {
}
