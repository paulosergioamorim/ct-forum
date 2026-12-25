package br.edu.ctforum.content.category.persistence

import br.edu.ctforum.shared.entity.UuidEntity
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.Table

@Entity
@Table(name = "category")
class Category(
    @Column(name = "name", nullable = false, length = 60)
    var name: String,
    @Column(name = "slug", nullable = false, length = 60, updatable = false)
    var slug: String,
    @Column(name = "description", nullable = false, length = 300)
    var description: String,
) : UuidEntity()
