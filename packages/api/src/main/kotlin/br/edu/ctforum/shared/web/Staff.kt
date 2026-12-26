package br.edu.ctforum.shared.web

import org.springframework.security.core.Authentication

/**
 * Moderators and admins: they ignore the course restriction of a category (phase-2 criterion 29) and the rate limit
 * (phase-3 criterion 14).
 */
fun Authentication.isStaff(): Boolean = authorities.any { it.authority == "ROLE_MODERATOR" || it.authority == "ROLE_ADMIN" }
