package br.ufes.ct.ct_forum_backend.user.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.util.UUID;

@Entity
@Table(name = "user_credentials", uniqueConstraints = @UniqueConstraint(
		name = "uk_user_credentials_user", columnNames = "user_id"))
public class UserCredential {

	@Id
	@GeneratedValue(strategy = GenerationType.UUID)
	private UUID id;

	@OneToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "user_id", nullable = false)
	private UserAccount user;

	@Column(name = "password_hash", nullable = false, length = 255)
	private String passwordHash;

	protected UserCredential() {
	}

	public UserCredential(UserAccount user, String passwordHash) {
		this.user = user;
		this.passwordHash = passwordHash;
		user.attachCredential(this);
	}

	public UUID getId() {
		return id;
	}

	public String getPasswordHash() {
		return passwordHash;
	}
}
