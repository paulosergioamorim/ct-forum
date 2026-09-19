package br.ufes.ct.ct_forum_backend.error;

import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.MDC;
import org.springframework.http.ProblemDetail;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.util.List;

@Component
public class ApiProblemFactory {

	public ProblemDetail create(ApiErrorCode error, HttpServletRequest request) {
		return create(error, request, List.of());
	}

	public ProblemDetail create(ApiErrorCode error, HttpServletRequest request, List<ApiFieldError> errors) {
		ProblemDetail problem = ProblemDetail.forStatusAndDetail(error.status(), error.detail());
		problem.setType(URI.create("urn:ct-forum:error:" + error.type()));
		problem.setTitle(error.title());
		problem.setInstance(URI.create(request.getRequestURI()));
		problem.setProperty("code", error.name());
		if (!errors.isEmpty()) {
			problem.setProperty("errors", errors);
		}
		String traceId = MDC.get("traceId");
		if (traceId != null && !traceId.isBlank()) {
			problem.setProperty("traceId", traceId);
		}
		return problem;
	}
}
