package br.edu.ctforum.shared.entity

import jakarta.persistence.Column
import jakarta.persistence.Id
import jakarta.persistence.MappedSuperclass
import jakarta.persistence.PostLoad
import jakarta.persistence.PostPersist
import jakarta.persistence.Transient
import org.hibernate.id.uuid.UuidVersion7Strategy
import org.springframework.data.domain.Persistable
import java.util.UUID

/**
 * Base of every entity whose id this application creates (AD-018): a UUID v7 assigned when the object is built, so
 * `id` is never null, a root comment can use it for `root_id` in the same INSERT, and ids order by creation time
 * (plan phase-1 door 2). `Persistable` tells Spring Data the object is new until it is saved or loaded, so `save` does
 * a plain INSERT and not a SELECT plus merge.
 *
 * Kotlin cannot expose the field as a `val id` property next to `Persistable.getId()`, so callers use `getId()`; the
 * field keeps the name `id` because JPQL and derived queries (`OrderByIdDesc`) read it.
 *
 * `UuidVersion7Strategy` is `@Internal` in Hibernate: this is the one place that uses it, so an upgrade that breaks it
 * is a change to this file (fallback: an own monotonic v7 generator).
 */
@MappedSuperclass
abstract class UuidEntity : Persistable<UUID> {
    @Id
    @Column(name = "id")
    private val id: UUID = UuidVersion7Strategy.INSTANCE.generateUuid(null)

    @Transient
    private var fresh: Boolean = true

    override fun getId(): UUID = id

    override fun isNew(): Boolean = fresh

    @PostPersist
    @PostLoad
    fun markNotNew() {
        fresh = false
    }
}
