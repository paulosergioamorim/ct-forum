package br.ufes.ct.ct_forum_backend.user.domain;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.CascadeType;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.persistence.Version;

import java.time.Instant;
import java.util.Collections;
import java.util.EnumSet;
import java.util.Set;
import java.util.UUID;

@Entity
@Table(name = "users", uniqueConstraints = {
		@UniqueConstraint(name = "uk_users_email", columnNames = "email"),
		@UniqueConstraint(name = "uk_users_username", columnNames = "username")
})
public class UserAccount {

	@Id
	@GeneratedValue(strategy = GenerationType.UUID)
	private UUID id;

	@Column(nullable = false, length = 320)
	private String email;

	@Column(nullable = false, length = 30)
	private String username;

	@Column(nullable = false, length = 120)
	private String name;

	@Column(name = "photo_url", length = 2048)
	private String photoUrl;

	@Column(length = 80)
	private String pronouns;

	@Column(length = 500)
	private String bio;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private UserStatus status = UserStatus.ACTIVE;

	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	@Column(name = "updated_at", nullable = false)
	private Instant updatedAt;

	@Column(name = "deactivated_at")
	private Instant deactivatedAt;

	@Version
	@Column(nullable = false)
	private long version;

	@ElementCollection(fetch = FetchType.EAGER)
	@CollectionTable(name = "user_roles", joinColumns = @JoinColumn(name = "user_id"))
	@Enumerated(EnumType.STRING)
	@Column(name = "role", nullable = false, length = 30)
	private Set<Role> roles = EnumSet.of(Role.STUDENT);

	@OneToOne(mappedBy = "user", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
	private UserCredential credential;

	protected UserAccount() {
	}

	public UserAccount(String email, String username, String name, String photoUrl, String pronouns, String bio) {
		this.email = email;
		this.username = username;
		this.name = name;
		this.photoUrl = photoUrl;
		this.pronouns = pronouns;
		this.bio = bio;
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

	public void updateProfile(String name, String photoUrl, String pronouns, String bio) {
		this.name = name;
		this.photoUrl = photoUrl;
		this.pronouns = pronouns;
		this.bio = bio;
	}

	public void addRole(Role role) {
		roles.add(role);
	}

	public void removeRole(Role role) {
		roles.remove(role);
	}

	public boolean hasRole(Role role) {
		return roles.contains(role);
	}

	public void deactivate() {
		status = UserStatus.DEACTIVATED;
		deactivatedAt = Instant.now();
	}

	public UUID getId() {
		return id;
	}

	public String getEmail() {
		return email;
	}

	public String getUsername() {
		return username;
	}

	public String getName() {
		return name;
	}

	public String getPhotoUrl() {
		return photoUrl;
	}

	public String getPronouns() {
		return pronouns;
	}

	public String getBio() {
		return bio;
	}

	public UserStatus getStatus() {
		return status;
	}

	public Instant getCreatedAt() {
		return createdAt;
	}

	public Instant getUpdatedAt() {
		return updatedAt;
	}

	public Instant getDeactivatedAt() {
		return deactivatedAt;
	}

	public Set<Role> getRoles() {
		return Collections.unmodifiableSet(roles);
	}

	public UserCredential getCredential() {
		return credential;
	}

	void attachCredential(UserCredential credential) {
		this.credential = credential;
	}
}
