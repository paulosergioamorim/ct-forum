package br.edu.ctforum.content.internal

import br.edu.ctforum.content.ContentAccountService
import br.edu.ctforum.content.ContentExportDto
import br.edu.ctforum.content.ErasedRemovalsDto
import br.edu.ctforum.content.attachment.AttachmentService
import br.edu.ctforum.content.comment.CommentService
import br.edu.ctforum.content.post.PostService
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional
import java.util.UUID

@Service
class ContentAccountServiceImpl(
    private val posts: PostService,
    private val comments: CommentService,
    private val attachments: AttachmentService,
) : ContentAccountService {
    @Transactional(readOnly = true)
    override fun export(sub: UUID): ContentExportDto =
        ContentExportDto(
            posts.exportOf(sub),
            comments.exportOf(sub),
            (posts.votesOf(sub) + comments.votesOf(sub)).sortedBy { it.createdAt },
            attachments.exportOf(sub),
        )

    @Transactional(propagation = Propagation.MANDATORY)
    override fun erase(
        sub: UUID,
        pseudonym: UUID,
        eraseContent: Boolean,
    ) {
        attachments.erase(sub, pseudonym)
        posts.erase(sub, pseudonym, eraseContent)
        comments.erase(sub, pseudonym, eraseContent)
    }

    @Transactional(propagation = Propagation.MANDATORY)
    override fun eraseExpiredRemovals(authorSub: UUID?): ErasedRemovalsDto =
        ErasedRemovalsDto(posts.eraseExpiredRemovals(authorSub), comments.eraseExpiredRemovals(authorSub))
}
