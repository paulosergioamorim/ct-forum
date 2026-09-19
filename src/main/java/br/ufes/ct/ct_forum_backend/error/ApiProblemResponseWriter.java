package br.ufes.ct.ct_forum_backend.error;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.json.JacksonJsonHttpMessageConverter;
import org.springframework.http.server.ServletServerHttpResponse;
import org.springframework.stereotype.Component;

import java.io.IOException;

@Component
public class ApiProblemResponseWriter {

	private static final Logger LOGGER = LoggerFactory.getLogger(ApiProblemResponseWriter.class);

	private final ApiProblemFactory problemFactory;
	private final JacksonJsonHttpMessageConverter converter = new JacksonJsonHttpMessageConverter();

	public ApiProblemResponseWriter(ApiProblemFactory problemFactory) {
		this.problemFactory = problemFactory;
	}

	public void write(HttpServletRequest request, HttpServletResponse response, ApiErrorCode error)
			throws IOException {
		write(request, response, error, null);
	}

	public void write(HttpServletRequest request, HttpServletResponse response, ApiErrorCode error,
			Exception exception) throws IOException {
		var log = LOGGER.atWarn().addKeyValue("error.code", error.name());
		if (exception != null) {
			log.addKeyValue("error.exception", exception.getClass().getSimpleName());
		}
		log.log("Security request rejected");
		ProblemDetail problem = problemFactory.create(error, request);
		response.setStatus(error.status().value());
		converter.write(problem, MediaType.APPLICATION_PROBLEM_JSON, new ServletServerHttpResponse(response));
	}
}
