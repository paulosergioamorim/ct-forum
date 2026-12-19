package br.edu.ctforum.account.internal

import kotlin.reflect.KProperty1

/** Where the data of each section of the export came from and what it is used for (plan lgpd criterion 4). */
enum class ExportSection(
    private val property: KProperty1<AccountExportResponse, *>,
    val source: String,
    val purpose: String,
) {
    IDENTITY(
        AccountExportResponse::identity,
        "The access token of this request, issued by the identity provider from your account there.",
        "To sign you in and to know your roles. The forum does not store your name or e-mail.",
    ),
    PROFILE(
        AccountExportResponse::profile,
        "Created from your username at your first access; changed by you, and by a moderator when you are banned.",
        "To show you as an author, to let others mention you, and to apply course restrictions and bans.",
    ),
    POSTS(
        AccountExportResponse::posts,
        "Written by you.",
        "To publish them in the forum and its search. Deleted and removed ones are not shown to readers.",
    ),
    COMMENTS(
        AccountExportResponse::comments,
        "Written by you.",
        "To publish them in the discussion of a post. Deleted and removed ones are not shown to readers.",
    ),
    VOTES(
        AccountExportResponse::votes,
        "Cast by you on posts and comments.",
        "To count the score of the content and to show you your own vote.",
    ),
    ATTACHMENTS(
        AccountExportResponse::attachments,
        "Uploaded by you.",
        "To show them on your posts. Files of a removed post are kept for a limited time as evidence of the moderation.",
    ),
    REPORTS(
        AccountExportResponse::reports,
        "Made by you about content of others.",
        "To let moderators review the reported content.",
    ),
    NOTIFICATIONS(
        AccountExportResponse::notifications,
        "Created by the forum when someone replies to you or mentions you.",
        "To tell you about activity that concerns you.",
    ),
    EMAIL_PREFERENCES(
        AccountExportResponse::emailPreferences,
        "Chosen by you: the switch of all emails and of each type of email.",
        "To know which emails the forum may send you.",
    ),
    MODERATION_ACTIONS(
        AccountExportResponse::moderationActions,
        "Recorded by the forum when a moderator bans or unbans you or removes your content.",
        "To enforce the rules of the forum and to keep a record of the moderation.",
    ), ;

    /** The name of the field of [AccountExportResponse]. */
    val field: String get() = property.name
}
