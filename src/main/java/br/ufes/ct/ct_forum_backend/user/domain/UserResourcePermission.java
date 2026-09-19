package br.ufes.ct.ct_forum_backend.user.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "user_resource_permissions", uniqueConstraints = @UniqueConstraint(
		name = "uk_user_resource_permission",
		columnNames = {"user_id", "resource_type", "resource_id", "permission"}))
public class UserResourcePermission {

	@Id
	@GeneratedValue(strategy = GenerationType.UUID)
	private UUID id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "user_id", nullable = false)
	private UserAccount user;

	@Enumerated(EnumType.STRING)
	@Column(name = "resource_type", nullable = false, length = 30)
	private ResourceType resourceType;

	@Column(name = "resource_id", nullable = false)
	private UUID resourceId;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 30)
	private Permission permission;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "granted_by", nullable = false)
	private UserAccount grantedBy;

	@Column(name = "granted_at", nullable = false)
	private Instant grantedAt;

	@Column(name = "revoked_at")
	private Instant revokedAt;

	protected UserResourcePermission() {
	}

	public UserResourcePermission(UserAccount user, ResourceReference resource, Permission permission,
			UserAccount grantedBy) {
		this.user = user;
		this.resourceType = resource.type();
		this.resourceId = resource.id();
		this.permission = permission;
		this.grantedBy = grantedBy;
		this.grantedAt = Instant.now();
	}

	public void revoke() {
		revokedAt = Instant.now();
	}

	public void restore(UserAccount grantedBy) {
		this.grantedBy = grantedBy;
		this.grantedAt = Instant.now();
		this.revokedAt = null;
	}

	public boolean isActive() {
		return revokedAt == null;
	}

	public UUID getId() {
		return id;
	}

	public ResourceReference getResource() {
		return new ResourceReference(resourceType, resourceId);
	}

	public Permission getPermission() {
		return permission;
	}
}
