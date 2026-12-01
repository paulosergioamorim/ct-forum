package br.edu.ctforum.content.internal

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.Table
import org.hibernate.annotations.UuidGenerator
import java.util.UUID

@Entity
@Table(name = "category")
class Category(
    @Column(name = "name", nullable = false, length = 60)
    var name: String,
    @Column(name = "slug", nullable = false, length = 60, updatable = false)
    var slug: String,
    @Column(name = "description", nullable = false, length = 300)
    var description: String,
) {
    @Id
    @UuidGenerator(style = UuidGenerator.Style.VERSION_7)
    @Column(name = "id")
    var id: UUID? = null
}
