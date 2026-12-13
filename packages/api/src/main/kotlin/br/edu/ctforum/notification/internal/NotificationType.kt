package br.edu.ctforum.notification.internal

enum class NotificationType { REPLY, MENTION }

/** What caused it; `sourceId` is the id of a post or of a comment accordingly. */
enum class SourceType { POST, COMMENT }
