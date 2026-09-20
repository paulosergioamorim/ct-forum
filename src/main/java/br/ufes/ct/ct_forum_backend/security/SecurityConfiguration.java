package br.ufes.ct.ct_forum_backend.security;

import br.ufes.ct.ct_forum_backend.error.ApiErrorCode;
import br.ufes.ct.ct_forum_backend.error.ApiProblemResponseWriter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
public class SecurityConfiguration {

	@Bean
	SecurityFilterChain applicationSecurity(HttpSecurity http, ApiProblemResponseWriter problemWriter) throws Exception {
		http.authorizeHttpRequests(authorize -> authorize
				.requestMatchers("/api/telemetry", "/actuator/health", "/error",
						"/swagger-ui", "/swagger-ui.html", "/swagger-ui/**", "/v3/api-docs/**",
						"/swagger-resources/**", "/webjars/**").permitAll()
				.requestMatchers("/api/auth/**").permitAll()
				.requestMatchers(HttpMethod.GET, "/api/users/**").permitAll()
				.requestMatchers(HttpMethod.GET, "/api/subforums/**").permitAll()
				.anyRequest().authenticated())
			.csrf(AbstractHttpConfigurer::disable)
			.sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
			.exceptionHandling(errors -> errors
					.authenticationEntryPoint((request, response, exception) ->
							problemWriter.write(request, response, ApiErrorCode.AUTHENTICATION_FAILED, exception))
					.accessDeniedHandler((request, response, exception) ->
							problemWriter.write(request, response, ApiErrorCode.FORBIDDEN, exception)))
			.oauth2ResourceServer(oauth2 -> oauth2
					.authenticationEntryPoint((request, response, exception) ->
							problemWriter.write(request, response, ApiErrorCode.AUTHENTICATION_FAILED, exception))
					.accessDeniedHandler((request, response, exception) ->
							problemWriter.write(request, response, ApiErrorCode.FORBIDDEN, exception))
					.jwt(jwt -> jwt.jwtAuthenticationConverter(jwtAuthenticationConverter())));
		return http.build();
	}

	@Bean
	PasswordEncoder passwordEncoder() {
		return Argon2PasswordEncoder.defaultsForSpringSecurity_v5_8();
	}

	private JwtAuthenticationConverter jwtAuthenticationConverter() {
		JwtGrantedAuthoritiesConverter roles = new JwtGrantedAuthoritiesConverter();
		roles.setAuthoritiesClaimName("roles");
		roles.setAuthorityPrefix("ROLE_");
		JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
		converter.setJwtGrantedAuthoritiesConverter(roles);
		return converter;
	}
}
