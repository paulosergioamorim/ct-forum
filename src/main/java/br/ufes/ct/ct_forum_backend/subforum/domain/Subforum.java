package br.ufes.ct.ct_forum_backend.subforum.domain;

import br.ufes.ct.ct_forum_backend.user.domain.UserAccount;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import org.hibernate.annotations.UuidGenerator;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "subforums")
public class Subforum {

	@Id
	@UuidGenerator(style = UuidGenerator.Style.VERSION_7)
	private UUID id;

	@Column(nullable = false, unique = true, length = 50)
	private String slug;

	@Column(nullable = false, length = 120)
	private String name;

	@Column(length = 500)
	private String description;

	@Enumerated(EnumType.STRING)
	@Column(name = "publication_policy", nullable = false, length = 30)
	private PublicationPolicy publicationPolicy;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "created_by", nullable = false)
	private UserAccount createdBy;

	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	@Column(name = "updated_at", nullable = false)
	private Instant updatedAt;

	protected Subforum() {
	}

	public Subforum(String slug, String name, String description, PublicationPolicy publicationPolicy,
			UserAccount createdBy) {
		this.slug = slug;
		this.name = name;
		this.description = description;
		this.publicationPolicy = publicationPolicy;
		this.createdBy = createdBy;
	}

	@PrePersist
	void onCreate() {
		Instant now = Instant.now();
		createdAt = now;
		updatedAt = now;
	}

	@PreUpdate
	void onUpdate() {
		updatedAt = Instant.now();
	}

	public void update(String name, String description, PublicationPolicy publicationPolicy) {
		this.name = name;
		this.description = description;
		this.publicationPolicy = publicationPolicy;
	}

	public UUID getId() {
		return id;
	}

	public String getSlug() {
		return slug;
	}

	public String getName() {
		return name;
	}

	public String getDescription() {
		return description;
	}

	public PublicationPolicy getPublicationPolicy() {
		return publicationPolicy;
	}

	public UserAccount getCreatedBy() {
		return createdBy;
	}
}
