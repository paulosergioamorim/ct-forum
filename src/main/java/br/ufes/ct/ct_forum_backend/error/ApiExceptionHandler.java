package br.ufes.ct.ct_forum_backend.error;

import br.ufes.ct.ct_forum_backend.auth.application.InvalidCredentialsException;
import br.ufes.ct.ct_forum_backend.subforum.application.SubforumAlreadyExistsException;
import br.ufes.ct.ct_forum_backend.subforum.application.SubforumNotFoundException;
import br.ufes.ct.ct_forum_backend.subforum.application.SubforumValidationException;
import br.ufes.ct.ct_forum_backend.user.application.UserAlreadyExistsException;
import br.ufes.ct.ct_forum_backend.user.application.UserNotFoundException;
import br.ufes.ct.ct_forum_backend.user.application.UserValidationException;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ProblemDetail;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.http.converter.HttpMessageNotReadableException;

import java.util.List;

@RestControllerAdvice
public class ApiExceptionHandler {

	private static final Logger LOGGER = LoggerFactory.getLogger(ApiExceptionHandler.class);

	private final ApiProblemFactory problemFactory;

	public ApiExceptionHandler(ApiProblemFactory problemFactory) {
		this.problemFactory = problemFactory;
	}

	@ExceptionHandler(UserValidationException.class)
	ProblemDetail handleValidation(UserValidationException exception, HttpServletRequest request) {
		return invalidRequest(exception.field(), exception.code(), request);
	}

	@ExceptionHandler(SubforumValidationException.class)
	ProblemDetail handleValidation(SubforumValidationException exception, HttpServletRequest request) {
		return invalidRequest(exception.field(), exception.code(), request);
	}

	private ProblemDetail invalidRequest(String field, String code, HttpServletRequest request) {
		LOGGER.atWarn()
				.addKeyValue("error.code", ApiErrorCode.INVALID_REQUEST.name())
				.addKeyValue("error.field", field)
				.addKeyValue("error.field_code", code)
				.log("API request rejected");
		return problemFactory.create(ApiErrorCode.INVALID_REQUEST, request,
				List.of(new ApiFieldError(field, code)));
	}

	@ExceptionHandler(MethodArgumentNotValidException.class)
	ProblemDetail handleBeanValidation(MethodArgumentNotValidException exception, HttpServletRequest request) {
		List<ApiFieldError> errors = exception.getBindingResult().getFieldErrors().stream()
				.map(error -> new ApiFieldError(error.getField(), "INVALID_VALUE"))
				.toList();
		LOGGER.atWarn()
				.addKeyValue("error.code", ApiErrorCode.INVALID_REQUEST.name())
				.addKeyValue("error.fields", errors)
				.log("API request rejected by bean validation");
		return problemFactory.create(ApiErrorCode.INVALID_REQUEST, request, errors);
	}

	@ExceptionHandler(HttpMessageNotReadableException.class)
	ProblemDetail handleUnreadableBody(HttpMessageNotReadableException exception, HttpServletRequest request) {
		LOGGER.atWarn()
				.addKeyValue("error.code", ApiErrorCode.INVALID_REQUEST.name())
				.addKeyValue("error.exception", exception.getMostSpecificCause().getClass().getSimpleName())
				.log("API request body could not be read");
		return problemFactory.create(ApiErrorCode.INVALID_REQUEST, request);
	}

	@ExceptionHandler(InvalidCredentialsException.class)
	ProblemDetail handleCredentials(HttpServletRequest request) {
		LOGGER.atWarn()
				.addKeyValue("error.code", ApiErrorCode.AUTHENTICATION_FAILED.name())
				.log("Authentication failed");
		return problemFactory.create(ApiErrorCode.AUTHENTICATION_FAILED, request);
	}

	@ExceptionHandler(AccessDeniedException.class)
	ProblemDetail handleAccessDenied(AccessDeniedException exception, HttpServletRequest request) {
		LOGGER.atWarn()
				.addKeyValue("error.code", ApiErrorCode.FORBIDDEN.name())
				.addKeyValue("error.reason", exception.getMessage())
				.log("Access denied");
		return problemFactory.create(ApiErrorCode.FORBIDDEN, request);
	}

	@ExceptionHandler(UserAlreadyExistsException.class)
	ProblemDetail handleRegistrationConflict(UserAlreadyExistsException exception, HttpServletRequest request) {
		LOGGER.atWarn()
				.addKeyValue("error.code", ApiErrorCode.ACCOUNT_REGISTRATION_FAILED.name())
				.addKeyValue("error.field", exception.field())
				.log("Account registration conflict");
		return problemFactory.create(ApiErrorCode.ACCOUNT_REGISTRATION_FAILED, request);
	}

	@ExceptionHandler(UserNotFoundException.class)
	ProblemDetail handleNotFound(HttpServletRequest request) {
		LOGGER.atWarn()
				.addKeyValue("error.code", ApiErrorCode.NOT_FOUND.name())
				.log("Requested resource was not found");
		return problemFactory.create(ApiErrorCode.NOT_FOUND, request);
	}

	@ExceptionHandler(SubforumNotFoundException.class)
	ProblemDetail handleSubforumNotFound(HttpServletRequest request) {
		LOGGER.atWarn()
				.addKeyValue("error.code", ApiErrorCode.NOT_FOUND.name())
				.log("Requested subforum was not found");
		return problemFactory.create(ApiErrorCode.NOT_FOUND, request);
	}

	@ExceptionHandler(SubforumAlreadyExistsException.class)
	ProblemDetail handleConflict(HttpServletRequest request) {
		LOGGER.atWarn()
				.addKeyValue("error.code", ApiErrorCode.RESOURCE_CONFLICT.name())
				.log("Subforum creation conflict");
		return problemFactory.create(ApiErrorCode.RESOURCE_CONFLICT, request);
	}

	@ExceptionHandler(Exception.class)
	ProblemDetail handleUnexpected(Exception exception, HttpServletRequest request) {
		LOGGER.atError()
				.addKeyValue("error.code", ApiErrorCode.INTERNAL_ERROR.name())
				.setCause(exception)
				.log("Unhandled API exception");
		return problemFactory.create(ApiErrorCode.INTERNAL_ERROR, request);
	}
}
