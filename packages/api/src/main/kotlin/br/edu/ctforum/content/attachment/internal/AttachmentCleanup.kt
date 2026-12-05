package br.edu.ctforum.content.attachment.internal

import org.slf4j.LoggerFactory
import org.springframework.context.annotation.Configuration
import org.springframework.scheduling.annotation.EnableScheduling
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Component
import java.time.Clock
import java.time.Duration
import java.time.Instant

/** What every key of a file starts with: the cleanup owns what is under it in the bucket. */
const val KEY_PREFIX = "attachments/"

/** How long an object that no row names is left alone. */
private val STRAY_LIFETIME: Duration = Duration.ofHours(24)

/** Turns on `@Scheduled` for [AttachmentCleanup]. */
@Configuration(proxyBeanMethods = false)
@EnableScheduling
class AttachmentSchedulingConfig

/**
 * Deletes the files that are due, every hour: first the row is claimed, then the object goes, then the row. Not one
 * transaction: no database connection waits for the storage. When the storage fails, the claimed row stays and the next
 * run takes it again; the other files are not held back.
 *
 * Then the bucket is swept: an upload that started before its url expired may finish after the row is gone, so an object
 * under [KEY_PREFIX] that no row names is deleted once it is 24 hours old. The bucket therefore belongs to one database.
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
        deleteStrays(now)
    }

    private fun deleteStrays(now: Instant) {
        try {
            storage.pages(KEY_PREFIX).forEach { page ->
                val old = page.filter { it.writtenAt <= now.minus(STRAY_LIFETIME) }.map { it.key }
                if (old.isNotEmpty()) (old - attachments.knownKeys(old)).forEach(storage::delete)
            }
        } catch (e: RuntimeException) {
            log.error("The bucket was not swept and will be swept again", e)
        }
    }
}
