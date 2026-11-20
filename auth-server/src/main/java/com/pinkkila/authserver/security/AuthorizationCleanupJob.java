package com.pinkkila.authserver.security;

import com.pinkkila.authserver.config.AppProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;

/**
 * Deletes stored OAuth authorizations that can't be used any more. Spring's {@code JdbcOAuth2AuthorizationService}
 * never deletes rows itself, not even on logout. Without this job, {@code oauth2_authorization} would grow with
 * every login and keep each user's tokens and email forever.
 * <p>
 * A row is deleted once every token in it expired more than {@code app.authorization-cleanup.retention} ago. The
 * grace period is for logout: Spring accepts an expired ID token as the {@code id_token_hint} as long as its row
 * exists, and the BFF's session can outlive the refresh token by its idle timeout.
 * <p>
 * Several instances running the job at the same time is harmless, because deleting the same rows twice changes
 * nothing.
 */
@Component
class AuthorizationCleanupJob {

    private static final Logger log = LoggerFactory.getLogger(AuthorizationCleanupJob.class);

    // GREATEST skips NULLs, so each row is judged by the tokens it has. A row without any token, which only the
    // consent flow creates (turned off here), would have no expiry and is never deleted.
    private static final String DELETE_EXPIRED = """
            DELETE FROM oauth2_authorization
            WHERE GREATEST(authorization_code_expires_at, access_token_expires_at, oidc_id_token_expires_at,
                           refresh_token_expires_at, user_code_expires_at, device_code_expires_at) < ?
            """;

    private final JdbcClient jdbcClient;

    private final Duration retention;

    AuthorizationCleanupJob(JdbcClient jdbcClient, AppProperties app) {
        this.jdbcClient = jdbcClient;
        this.retention = app.authorizationCleanup().retention();
    }

    @Scheduled(cron = "${app.authorization-cleanup.cron}")
    void deleteExpiredAuthorizations() {
        OffsetDateTime cutoff = OffsetDateTime.now(ZoneOffset.UTC).minus(this.retention);
        int deleted = this.jdbcClient.sql(DELETE_EXPIRED).param(cutoff).update();
        if (deleted > 0) {
            log.info("Deleted expired OAuth authorizations: count={}", deleted);
        }
        else {
            log.debug("No expired OAuth authorizations to delete");
        }
    }

}
