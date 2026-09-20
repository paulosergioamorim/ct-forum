package br.ufes.ct.ct_forum_backend.subforum.application;

public class SubforumValidationException extends RuntimeException {

	private final String field;
	private final String code;

	public SubforumValidationException(String field, String code) {
		this.field = field;
		this.code = code;
	}

	public String field() {
		return field;
	}

	public String code() {
		return code;
	}
}
