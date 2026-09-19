package br.ufes.ct.ct_forum_backend.auth.application;

public record LoginCommand(String email, String password) {
}
