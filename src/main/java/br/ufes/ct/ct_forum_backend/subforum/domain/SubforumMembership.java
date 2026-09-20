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
import jakarta.persistence.Table;
import org.hibernate.annotations.UuidGenerator;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "subforum_memberships")
public class SubforumMembership {

	@Id
	@UuidGenerator(style = UuidGenerator.Style.VERSION_7)
	private UUID id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "subforum_id", nullable = false)
	private Subforum subforum;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "user_id", nullable = false)
	private UserAccount user;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 30)
	private SubforumMembershipRole role;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "granted_by", nullable = false)
	private UserAccount grantedBy;

	@Column(name = "granted_at", nullable = false)
	private Instant grantedAt;

	@Column(name = "revoked_at")
	private Instant revokedAt;

	protected SubforumMembership() {
	}

	public SubforumMembership(Subforum subforum, UserAccount user, SubforumMembershipRole role,
			UserAccount grantedBy) {
		this.subforum = subforum;
		this.user = user;
		this.role = role;
		this.grantedBy = grantedBy;
		this.grantedAt = Instant.now();
	}

	public void revoke() {
		revokedAt = Instant.now();
	}

	public void restore(UserAccount actor) {
		grantedBy = actor;
		grantedAt = Instant.now();
		revokedAt = null;
	}

	public boolean isActive() {
		return revokedAt == null;
	}
}
