DELETE FROM user_roles WHERE role = 'MODERATOR';

ALTER TABLE user_roles DROP CONSTRAINT ck_user_roles_role;
ALTER TABLE user_roles ADD CONSTRAINT ck_user_roles_role
    CHECK (role IN ('STUDENT', 'PROFESSOR', 'ADMINISTRATOR'));

DROP TABLE user_resource_permissions;
DROP TABLE IF EXISTS auth_tokens;

CREATE TABLE subforums (
    id UUID PRIMARY KEY,
    slug VARCHAR(50) NOT NULL,
    name VARCHAR(120) NOT NULL,
    description VARCHAR(500),
    publication_policy VARCHAR(30) NOT NULL,
    created_by UUID NOT NULL REFERENCES users (id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_subforums_slug UNIQUE (slug),
    CONSTRAINT ck_subforums_slug CHECK (slug ~ '^[a-z0-9][a-z0-9-]{2,49}$'),
    CONSTRAINT ck_subforums_publication_policy
        CHECK (publication_policy IN ('AUTHENTICATED', 'EXPLICIT_PERMISSION'))
);

CREATE TABLE subforum_memberships (
    id UUID PRIMARY KEY,
    subforum_id UUID NOT NULL REFERENCES subforums (id) ON DELETE CASCADE,
    user_id UUID NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    role VARCHAR(30) NOT NULL,
    granted_by UUID NOT NULL REFERENCES users (id),
    granted_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    revoked_at TIMESTAMPTZ,
    CONSTRAINT uk_subforum_membership UNIQUE (subforum_id, user_id, role),
    CONSTRAINT ck_subforum_memberships_role CHECK (role IN ('OWNER', 'MODERATOR', 'PUBLISHER'))
);

CREATE INDEX ix_subforum_memberships_lookup
    ON subforum_memberships (subforum_id, user_id, role);

CREATE TABLE subforum_bans (
    id UUID PRIMARY KEY,
    subforum_id UUID NOT NULL REFERENCES subforums (id) ON DELETE CASCADE,
    user_id UUID NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    banned_by UUID NOT NULL REFERENCES users (id),
    reason VARCHAR(500),
    banned_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    revoked_at TIMESTAMPTZ,
    CONSTRAINT uk_subforum_ban UNIQUE (subforum_id, user_id)
);

CREATE INDEX ix_subforum_bans_lookup ON subforum_bans (subforum_id, user_id);
