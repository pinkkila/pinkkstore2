package com.pinkkila.authserver.account;

import org.springframework.data.relational.core.mapping.Table;

/**
 * A role of a {@link UserAccount}. Part of the account aggregate, stored in {@code user_account_role}.
 */
@Table("user_account_role")
public record UserAccountRole(Role role) {
}
