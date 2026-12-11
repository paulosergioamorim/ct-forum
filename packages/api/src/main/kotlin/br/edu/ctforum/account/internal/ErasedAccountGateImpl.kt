package br.edu.ctforum.account.internal

import br.edu.ctforum.account.ErasedAccountGate
import br.edu.ctforum.shared.ProblemWriter
import br.edu.ctforum.shared.subjectId
import jakarta.servlet.Filter
import jakarta.servlet.FilterChain
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.springframework.http.HttpStatus
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.security.oauth2.jwt.Jwt
import org.springframework.stereotype.Component
import org.springframework.web.filter.OncePerRequestFilter

@Component
class ErasedAccountGateImpl(
    private val deletions: AccountDeletionRepository,
    private val problems: ProblemWriter,
) : ErasedAccountGate {
    override fun filter(): Filter = ErasedAccountFilter(deletions, problems)
}

/**
 * A token issued before the deletion stays valid until it expires, so the API refuses it itself (plan lgpd criterion
 * 21). It looks at the token and not at the path: there is no way to write a path that escapes it.
 */
private class ErasedAccountFilter(
    private val deletions: AccountDeletionRepository,
    private val problems: ProblemWriter,
) : OncePerRequestFilter() {
    override fun doFilterInternal(
        request: HttpServletRequest,
        response: HttpServletResponse,
        chain: FilterChain,
    ) {
        val jwt = SecurityContextHolder.getContext().authentication?.principal as? Jwt
        if (jwt != null && deletions.existsBySubAndErasedAtIsNotNull(jwt.subjectId)) {
            response.setHeader("WWW-Authenticate", "Bearer")
            problems.write(response, HttpStatus.UNAUTHORIZED, "This account was deleted.", "account_deleted")
            return
        }
        chain.doFilter(request, response)
    }
}
