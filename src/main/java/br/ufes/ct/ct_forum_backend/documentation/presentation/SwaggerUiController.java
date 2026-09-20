package br.ufes.ct.ct_forum_backend.documentation.presentation;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class SwaggerUiController {

	@GetMapping({ "/swagger-ui", "/swagger-ui/" })
	String redirectToSwaggerUiIndex() {
		return "redirect:/swagger-ui/index.html";
	}
}
