package br.edu.ctforum.docs.http

import br.edu.ctforum.security.core.RateLimitRoutes
import io.swagger.v3.oas.models.Components
import io.swagger.v3.oas.models.OpenAPI
import io.swagger.v3.oas.models.Operation
import io.swagger.v3.oas.models.PathItem
import io.swagger.v3.oas.models.headers.Header
import io.swagger.v3.oas.models.info.Info
import io.swagger.v3.oas.models.media.ArraySchema
import io.swagger.v3.oas.models.media.Content
import io.swagger.v3.oas.models.media.IntegerSchema
import io.swagger.v3.oas.models.media.MediaType
import io.swagger.v3.oas.models.media.ObjectSchema
import io.swagger.v3.oas.models.media.Schema
import io.swagger.v3.oas.models.media.StringSchema
import io.swagger.v3.oas.models.responses.ApiResponse
import io.swagger.v3.oas.models.security.OAuthFlow
import io.swagger.v3.oas.models.security.OAuthFlows
import io.swagger.v3.oas.models.security.Scopes
import io.swagger.v3.oas.models.security.SecurityRequirement
import io.swagger.v3.oas.models.security.SecurityScheme
import io.swagger.v3.oas.models.servers.Server
import org.springdoc.core.customizers.OpenApiCustomizer
import org.springframework.beans.factory.annotation.Value
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration

private const val OIDC = "keycloak"
internal const val PROBLEM = "ProblemDetail"
private const val API_PREFIX = "/api/v1"
private val PATH_VARIABLE = Regex("\\{[^}]+}")

@Configuration
class OpenApiConfig {
    @Bean
    fun openApi(
        @Value($$"${spring.security.oauth2.resourceserver.jwt.issuer-uri}") issuer: String,
    ): OpenAPI {
        val pkce =
            OAuthFlow()
                .authorizationUrl("$issuer/protocol/openid-connect/auth")
                .tokenUrl("$issuer/protocol/openid-connect/token")
                .scopes(Scopes().addString("openid", "OpenID Connect"))
        pkce.addExtension("x-usePkce", "SHA-256")
        pkce.addExtension("x-scalar-client-id", "forum-web")
        val scheme =
            SecurityScheme()
                .type(SecurityScheme.Type.OAUTH2)
                .description("Keycloak login (Authorization Code + PKCE, public client forum-web)")
                .flows(OAuthFlows().authorizationCode(pkce))
        return OpenAPI()
            .info(Info().title("Forum API").version("v1").description("University forum API (resource server)"))
            .servers(listOf(Server().url("http://localhost:8080")))
            .components(
                Components().addSecuritySchemes(OIDC, scheme),
            )
    }

    /** Documents the shared error contract (plan door 3) on every authenticated route. */
    @Bean
    fun errorResponses(rateLimitRoutes: RateLimitRoutes): OpenApiCustomizer =
        OpenApiCustomizer { api ->
            api.components.addSchemas(PROBLEM, problemSchema())
            val routes = api.paths.orEmpty().filterKeys { it.startsWith(API_PREFIX) }
            routes.forEach { (path, item) ->
                item.readOperationsMap().forEach { (httpMethod, op) ->
                    documentErrors(path, item, httpMethod, op, rateLimitRoutes)
                }
            }
        }

    private fun documentErrors(
        path: String,
        item: PathItem,
        httpMethod: PathItem.HttpMethod,
        op: Operation,
        rateLimitRoutes: RateLimitRoutes,
    ) {
        op.addSecurityItem(SecurityRequirement().addList(OIDC))
        op.responses.addApiResponse(
            "401",
            problem("Missing, expired or invalid token (`unauthenticated`), or one of a deleted account (`account_deleted`)"),
        )
        // A 400 described on the controller is kept.
        if (takesUuid(op) && !op.responses.containsKey("400")) {
            op.responses.addApiResponse("400", problem("An id that is not a UUID (`validation_failed`)"))
        }
        if (op.requestBody != null) {
            op.responses.addApiResponse("415", problem("The body is not `application/json` (`unsupported_media_type`)"))
        }
        // A 403 described on the controller is kept.
        if (canBeRefused(path, item, op) && !op.responses.containsKey("403")) {
            op.responses.addApiResponse(
                "403",
                problem("Caller lacks the required role (`forbidden`) or is banned (`user_banned`)"),
            )
        }
        op.responses.addApiResponse("500", problem("Unexpected error (code `internal_error`)"))
        if (isRateLimited(rateLimitRoutes, httpMethod, path)) {
            op.responses.addApiResponse("429", tooManyRequests())
        }
        // Every 4xx is problem+json, whatever springdoc inferred for a response declared with @ApiResponse.
        op.responses.forEach { (status, response) ->
            if (status.startsWith("4")) response.content = problem("").content
        }
    }

    /**
     * Whether the route can answer 403 for a role or a ban. Reads under `/admin` and `/moderation` ask for a role; other
     * reads ask for none. The deletion of the own account asks for none and is open to a banned user (plan lgpd Surface).
     */
    private fun canBeRefused(
        path: String,
        item: PathItem,
        op: Operation,
    ): Boolean {
        val asksRole = path.startsWith("$API_PREFIX/admin") || path.startsWith("$API_PREFIX/moderation")
        val isRead = item.get == op
        val isOwnDeletion = path == "$API_PREFIX/me/deletion"
        return asksRole || (!isRead && !isOwnDeletion)
    }

    private fun takesUuid(op: Operation): Boolean = op.parameters.orEmpty().any { it.schema.format == "uuid" }

    private fun isRateLimited(
        rateLimitRoutes: RateLimitRoutes,
        httpMethod: PathItem.HttpMethod,
        path: String,
    ): Boolean = rateLimitRoutes.actionFor(httpMethod.name, path.replace(PATH_VARIABLE, "x")) != null

    private fun tooManyRequests(): ApiResponse =
        problem("Too many requests for this action (code `rate_limited`); wait `Retry-After` seconds")
            .addHeaderObject(
                "Retry-After",
                Header().description("Seconds until the next attempt").schema(IntegerSchema()),
            )

    private fun problem(description: String): ApiResponse =
        ApiResponse()
            .description(description)
            .content(
                Content().addMediaType(
                    "application/problem+json",
                    MediaType().schema(Schema<Any>().`$ref`("#/components/schemas/$PROBLEM")),
                ),
            )

    private fun problemSchema(): Schema<*> =
        ObjectSchema()
            .description("RFC 9457 problem details with a stable machine-readable `code`")
            .addProperty("type", StringSchema())
            .addProperty("title", StringSchema())
            .addProperty("status", IntegerSchema().format("int32"))
            .addProperty("detail", StringSchema())
            .addProperty("instance", StringSchema())
            .addProperty(
                "code",
                StringSchema()._enum(br.edu.ctforum.shared.error.ApiException.CODES),
            ).addProperty(
                "errors",
                ArraySchema()
                    .description("The invalid members of the request body; present only when they can be told apart")
                    .items(
                        ObjectSchema()
                            .addProperty("field", StringSchema().description("As `name` or `allowedCourseIds[0]`"))
                            .addProperty("detail", StringSchema())
                            .required(listOf("field", "detail")),
                    ),
            ).required(listOf("status", "title", "detail", "code"))
}
