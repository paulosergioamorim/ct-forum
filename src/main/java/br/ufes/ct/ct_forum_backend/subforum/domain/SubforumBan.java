package br.ufes.ct.ct_forum_backend.subforum.domain;

import br.ufes.ct.ct_forum_backend.user.domain.UserAccount;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import org.hibernate.annotations.UuidGenerator;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "subforum_bans")
public class SubforumBan {

	@Id
	@UuidGenerator(style = UuidGenerator.Style.VERSION_7)
	private UUID id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "subforum_id", nullable = false)
	private Subforum subforum;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "user_id", nullable = false)
	private UserAccount user;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "banned_by", nullable = false)
	private UserAccount bannedBy;

	@Column(length = 500)
	private String reason;

	@Column(name = "banned_at", nullable = false)
	private Instant bannedAt;

	@Column(name = "revoked_at")
	private Instant revokedAt;

	protected SubforumBan() {
	}

	public SubforumBan(Subforum subforum, UserAccount user, UserAccount bannedBy, String reason) {
		this.subforum = subforum;
		this.user = user;
		this.bannedBy = bannedBy;
		this.reason = reason;
		this.bannedAt = Instant.now();
	}

	public void revoke() {
		revokedAt = Instant.now();
	}

	public void restore(UserAccount actor, String newReason) {
		bannedBy = actor;
		reason = newReason;
		bannedAt = Instant.now();
		revokedAt = null;
	}

	public boolean isActive() {
		return revokedAt == null;
	}
}
