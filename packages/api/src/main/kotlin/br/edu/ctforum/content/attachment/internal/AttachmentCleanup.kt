package br.edu.ctforum.content.attachment.internal

import org.slf4j.LoggerFactory
import org.springframework.context.annotation.Configuration
import org.springframework.scheduling.annotation.EnableScheduling
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Component
import java.time.Clock

/** Turns on `@Scheduled` for [AttachmentCleanup]. */
@Configuration(proxyBeanMethods = false)
@EnableScheduling
class AttachmentSchedulingConfig

/**
 * Deletes the files that are due, every hour: first the row is claimed, then the object goes, then the row. Not one
 * transaction: no database connection waits for the storage. When the storage fails, the claimed row stays and the next
 * run takes it again; the other files are not held back.
 */
@Component
class AttachmentCleanup(
    private val attachments: AttachmentRepository,
    private val storage: ObjectStorage,
    private val clock: Clock,
) {
    private val log = LoggerFactory.getLogger(javaClass)

    @Scheduled(fixedDelayString = "PT1H")
    fun run() {
        val now = clock.instant()
        attachments.findDue(now).forEach { file ->
            try {
                if (attachments.claim(file.getId(), now) == 1) {
                    storage.delete(file.storageKey)
                    attachments.deleteById(file.getId())
                }
            } catch (e: RuntimeException) {
                log.error("Attachment {} was not deleted and will be tried again", file.getId(), e)
            }
        }
    }
}
