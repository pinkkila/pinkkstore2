package com.pinkkila.authserver.security;

import com.pinkkila.authserver.account.UserAccount;
import com.pinkkila.authserver.account.UserAccountRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

/**
 * Loads a user by the email typed on the login page.
 * <p>
 * The returned principal is a standard Spring Security {@link User} whose <em>username is the account's UUID</em>,
 * not the email. {@code Authentication.getName()} is therefore the stable user id, so Spring Authorization Server
 * puts the id into the {@code sub} claim, and changing an email never changes {@code sub}. A standard {@code User}
 * also serializes without custom Jackson mixins when authorizations are stored in the database.
 */
@Service
@RequiredArgsConstructor
public class AccountUserDetailsService implements UserDetailsService {

    private final UserAccountRepository accounts;

    @Override
    public UserDetails loadUserByUsername(String email) throws UsernameNotFoundException {
        return accounts.findByEmail(UserAccount.normalizeEmail(email))
                .map(AccountUserDetailsService::toUserDetails)
                // No email in the message: it would end up in logs
                .orElseThrow(() -> new UsernameNotFoundException("No account for the given email"));
    }

    private static UserDetails toUserDetails(UserAccount account) {
        return User.withUsername(account.getId().toString())
                .password(account.getPasswordHash())
                .disabled(!account.isEnabled())
                .roles(account.roleNames().toArray(String[]::new))
                .build();
    }

}
