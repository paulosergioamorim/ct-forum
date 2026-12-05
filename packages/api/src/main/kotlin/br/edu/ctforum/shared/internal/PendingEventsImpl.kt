package br.edu.ctforum.shared.internal

import br.edu.ctforum.shared.PendingEvents
import org.springframework.stereotype.Component
import java.util.UUID

@Component
class PendingEventsImpl : PendingEvents {
    override fun replaceSub(
        sub: UUID,
        pseudonym: UUID,
    ): Unit = TODO("S3")
}
