package br.ufes.ct.ct_forum_backend.subforum.application;

public record UpdateSubforumCommand(String name, String description, String publicationPolicy) {
}
