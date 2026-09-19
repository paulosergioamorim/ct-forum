CREATE TABLE users (
    id UUID PRIMARY KEY,
    email VARCHAR(320) NOT NULL,
    username VARCHAR(30) NOT NULL,
    name VARCHAR(120) NOT NULL,
    photo_url VARCHAR(2048),
    pronouns VARCHAR(80),
    bio VARCHAR(500),
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deactivated_at TIMESTAMPTZ,
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT ck_users_status CHECK (status IN ('ACTIVE', 'DEACTIVATED'))
);

CREATE UNIQUE INDEX ux_users_email_normalized ON users (LOWER(email));
CREATE UNIQUE INDEX ux_users_username_normalized ON users (LOWER(username));

CREATE TABLE user_credentials (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL UNIQUE REFERENCES users (id) ON DELETE CASCADE,
    password_hash VARCHAR(255) NOT NULL
);

CREATE TABLE user_roles (
    user_id UUID NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    role VARCHAR(30) NOT NULL,
    PRIMARY KEY (user_id, role),
    CONSTRAINT ck_user_roles_role CHECK (role IN ('STUDENT', 'PROFESSOR', 'MODERATOR', 'ADMINISTRATOR'))
);

CREATE TABLE user_resource_permissions (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    resource_type VARCHAR(30) NOT NULL,
    resource_id UUID NOT NULL,
    permission VARCHAR(30) NOT NULL,
    granted_by UUID NOT NULL REFERENCES users (id),
    granted_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    revoked_at TIMESTAMPTZ,
    CONSTRAINT uk_user_resource_permission UNIQUE (user_id, resource_type, resource_id, permission),
    CONSTRAINT ck_user_resource_permissions_type CHECK (resource_type IN ('SUBFORUM')),
    CONSTRAINT ck_user_resource_permissions_permission CHECK (permission IN ('PUBLISH', 'MODERATE'))
);

CREATE INDEX ix_user_resource_permissions_resource
    ON user_resource_permissions (resource_type, resource_id, permission);
