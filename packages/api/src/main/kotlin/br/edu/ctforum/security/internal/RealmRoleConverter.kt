package br.edu.ctforum.security.internal

import org.springframework.core.convert.converter.Converter
import org.springframework.security.authentication.AbstractAuthenticationToken
import org.springframework.security.core.GrantedAuthority
import org.springframework.security.core.authority.SimpleGrantedAuthority
import org.springframework.security.oauth2.jwt.Jwt
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter

/** Maps Keycloak `realm_access.roles` to `ROLE_*` authorities. A missing claim yields no authorities. */
class RealmRoleConverter : Converter<Jwt, AbstractAuthenticationToken> {
    private val delegate =
        JwtAuthenticationConverter().apply {
            setJwtGrantedAuthoritiesConverter(::authorities)
        }

    override fun convert(source: Jwt): AbstractAuthenticationToken = delegate.convert(source)

    companion object {
        fun authorities(jwt: Jwt): Collection<GrantedAuthority> {
            val realmAccess = jwt.getClaim<Map<String, Any>>("realm_access") ?: return emptyList()
            val roles = realmAccess["roles"] as? Collection<*> ?: return emptyList()
            return roles.filterIsInstance<String>().map { SimpleGrantedAuthority("ROLE_$it") }
        }
    }
}
