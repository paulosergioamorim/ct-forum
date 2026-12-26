package br.edu.ctforum.account.http

import br.edu.ctforum.account.core.AccountExportResponse
import br.edu.ctforum.account.core.ExportService
import br.edu.ctforum.account.core.IdentityResponse
import br.edu.ctforum.shared.web.subjectId
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.http.HttpStatus
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.security.oauth2.jwt.Jwt
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController

@RestController
@Tag(name = "me")
@RequestMapping("/api/v1")
class ExportController(
    private val exports: ExportService,
) {
    @GetMapping("/me/export", produces = ["application/json"])
    @Operation(operationId = "exportMyData")
    @ResponseStatus(HttpStatus.OK)
    fun export(
        @AuthenticationPrincipal jwt: Jwt,
    ): AccountExportResponse =
        exports.export(
            jwt.subjectId,
            IdentityResponse(jwt.getClaimAsString("name"), jwt.getClaimAsString("email"), jwt.getClaimAsString("preferred_username")),
        )
}
