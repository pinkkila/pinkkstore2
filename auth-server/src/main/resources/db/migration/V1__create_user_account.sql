CREATE TABLE user_account
(
    id            uuid PRIMARY KEY     DEFAULT uuidv7(),
    email         text        NOT NULL,
    password_hash text        NOT NULL,
    enabled       boolean     NOT NULL DEFAULT true,
    created_at    timestamptz NOT NULL DEFAULT now(),
    version       bigint      NOT NULL
);

-- Emails are stored lower-cased by the application. This index is the safety net.
CREATE UNIQUE INDEX user_account_email_uk ON user_account (lower(email));

CREATE TABLE user_account_role
(
    user_account_id uuid NOT NULL REFERENCES user_account (id) ON DELETE CASCADE,
    role            text NOT NULL CHECK (role IN ('CUSTOMER', 'EMPLOYEE', 'ADMIN')),
    PRIMARY KEY (user_account_id, role)
);
