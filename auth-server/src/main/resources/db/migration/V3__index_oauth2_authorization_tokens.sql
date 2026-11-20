-- Spring Authorization Server finds authorizations by token value: the code exchange, every refresh, logout (by the
-- ID token) and userinfo each search one of these columns. Token revocation and introspection don't know the token
-- type, so they search all seven columns at once (state = ? OR authorization_code_value = ? OR ...). Every column
-- gets an index, so PostgreSQL can answer that query from the indexes too, instead of reading the whole table.
--
-- Hash indexes, because every lookup is an exact match and a hash index stores a 4-byte hash instead of the value.
-- A B-tree entry can't be larger than about 2.7 kB, and a JWT with more claims could outgrow that and make inserts
-- fail. Hash indexes don't store NULLs, so the columns this server doesn't use (device and user codes) cost almost
-- nothing.

CREATE INDEX oauth2_authorization_state_idx ON oauth2_authorization USING hash (state);
CREATE INDEX oauth2_authorization_authorization_code_value_idx ON oauth2_authorization USING hash (authorization_code_value);
CREATE INDEX oauth2_authorization_access_token_value_idx ON oauth2_authorization USING hash (access_token_value);
CREATE INDEX oauth2_authorization_oidc_id_token_value_idx ON oauth2_authorization USING hash (oidc_id_token_value);
CREATE INDEX oauth2_authorization_refresh_token_value_idx ON oauth2_authorization USING hash (refresh_token_value);
CREATE INDEX oauth2_authorization_user_code_value_idx ON oauth2_authorization USING hash (user_code_value);
CREATE INDEX oauth2_authorization_device_code_value_idx ON oauth2_authorization USING hash (device_code_value);
