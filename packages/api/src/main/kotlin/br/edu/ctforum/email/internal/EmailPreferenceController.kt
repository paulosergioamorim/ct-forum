package br.edu.ctforum.email.internal

import br.edu.ctforum.email.EmailType
import br.edu.ctforum.shared.web.subjectId
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.responses.ApiResponse
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.validation.Valid
import jakarta.validation.constraints.NotNull
import org.springframework.http.HttpStatus
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.security.oauth2.jwt.Jwt
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController

data class EmailPreferencesResponse(
    val enabled: Boolean,
    val types: List<EmailTypeResponse>,
)

data class GlobalEmailPreferenceResponse(
    val enabled: Boolean,
)

data class EmailTypeResponse(
    val type: EmailType,
    val enabled: Boolean,
)

data class UpdateEmailPreferenceRequest(
    @field:NotNull
    val enabled: Boolean?,
)

/** Every route acts on the caller's own switches. */
@RestController
@Tag(name = "email-preferences")
@RequestMapping("/api/v1")
class EmailPreferenceController(
    private val preferences: EmailPreferenceService,
) {
    @GetMapping("/me/email-preferences", produces = ["application/json"])
    @Operation(operationId = "getEmailPreferences")
    @ResponseStatus(HttpStatus.OK)
    fun get(
        @AuthenticationPrincipal jwt: Jwt,
    ): EmailPreferencesResponse = preferences.get(jwt.subjectId)

    @PutMapping("/me/email-preferences", consumes = ["application/json"], produces = ["application/json"])
    @Operation(operationId = "updateEmailPreferences")
    @ResponseStatus(HttpStatus.OK)
    @ApiResponse(responseCode = "400", description = "`enabled` is missing or not a boolean (`validation_failed`)")
    fun updateGlobal(
        @AuthenticationPrincipal jwt: Jwt,
        @Valid @RequestBody request: UpdateEmailPreferenceRequest,
    ): GlobalEmailPreferenceResponse = preferences.setGlobal(jwt.subjectId, requireNotNull(request.enabled))

    @PutMapping("/me/email-preferences/types/{type}", consumes = ["application/json"], produces = ["application/json"])
    @Operation(operationId = "updateEmailTypePreference")
    @ResponseStatus(HttpStatus.OK)
    @ApiResponse(responseCode = "400", description = "`enabled` is missing or not a boolean (`validation_failed`)")
    @ApiResponse(responseCode = "404", description = "Unknown email type (`email_type_not_found`)")
    fun updateType(
        @AuthenticationPrincipal jwt: Jwt,
        @PathVariable type: String,
        @Valid @RequestBody request: UpdateEmailPreferenceRequest,
    ): EmailTypeResponse = preferences.setType(jwt.subjectId, type, requireNotNull(request.enabled))
}
