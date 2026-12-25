package br.edu.ctforum.course.persistence

import br.edu.ctforum.shared.entity.UuidEntity
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.Table

@Entity
@Table(name = "course")
class Course(
    @Column(name = "name", nullable = false, length = 80)
    var name: String,
) : UuidEntity()
