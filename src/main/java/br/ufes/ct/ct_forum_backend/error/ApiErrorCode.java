package br.ufes.ct.ct_forum_backend.error;

import org.springframework.http.HttpStatus;

public enum ApiErrorCode {

	INVALID_REQUEST(HttpStatus.BAD_REQUEST, "invalid-request", "Invalid request",
			"The request could not be processed."),
	AUTHENTICATION_FAILED(HttpStatus.UNAUTHORIZED, "authentication-failed", "Authentication failed",
			"The request could not be authenticated."),
	FORBIDDEN(HttpStatus.FORBIDDEN, "forbidden", "Access denied",
			"You are not allowed to perform this action."),
	ACCOUNT_REGISTRATION_FAILED(HttpStatus.CONFLICT, "account-registration-failed", "Registration failed",
			"The account could not be registered."),
	RESOURCE_CONFLICT(HttpStatus.CONFLICT, "resource-conflict", "Resource conflict",
			"The requested change conflicts with an existing resource."),
	NOT_FOUND(HttpStatus.NOT_FOUND, "not-found", "Resource not found",
			"The requested resource was not found."),
	INTERNAL_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, "internal-error", "Internal server error",
			"An unexpected error occurred.");

	private final HttpStatus status;
	private final String type;
	private final String title;
	private final String detail;

	ApiErrorCode(HttpStatus status, String type, String title, String detail) {
		this.status = status;
		this.type = type;
		this.title = title;
		this.detail = detail;
	}

	public HttpStatus status() {
		return status;
	}

	public String type() {
		return type;
	}

	public String title() {
		return title;
	}

	public String detail() {
		return detail;
	}
}
