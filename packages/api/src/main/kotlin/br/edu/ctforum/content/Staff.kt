package br.edu.ctforum.content

import org.springframework.security.core.Authentication

/** Moderators and admins ignore the course restriction of a category (criterion 29). */
fun Authentication.isStaff(): Boolean = authorities.any { it.authority == "ROLE_MODERATOR" || it.authority == "ROLE_ADMIN" }
