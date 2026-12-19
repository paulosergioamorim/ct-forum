package br.edu.ctforum.notification.internal

/** `REPLY` and `MENTION` are ways someone reached you; `MODERATION` is a decision about you. */
enum class NotificationType { REPLY, MENTION, MODERATION }

/** What caused it; `sourceId` is the id of a post, of a comment or of a moderation action accordingly. */
enum class SourceType { POST, COMMENT, MODERATION_ACTION }

/** What the moderator decided, as a `MODERATION` notification tells it. */
enum class ModerationKind { BAN, UNBAN, REMOVE_POST, REMOVE_COMMENT }
