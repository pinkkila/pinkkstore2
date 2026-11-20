package com.pinkkila.authserver.security;

import com.pinkkila.authserver.IntegrationTest;
import com.pinkkila.authserver.account.UserAccount;
import com.pinkkila.authserver.account.UserAccountRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Authenticates through the same {@link DaoAuthenticationProvider} logic that form login uses.
 */
@IntegrationTest
@DisplayName("Email login")
class AccountUserDetailsServiceTests {

    private static final String PASSWORD = "correct horse battery staple";

    @Autowired
    private UserDetailsService userDetailsService;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private UserAccountRepository accounts;

    private DaoAuthenticationProvider provider;

    @BeforeEach
    void setUp() {
        provider = new DaoAuthenticationProvider(userDetailsService);
        provider.setPasswordEncoder(passwordEncoder);
    }

    @Test
    @DisplayName("Should sign in with the correct email and password, with the user's UUID as the name")
    void authenticate_CorrectCredentials_NameIsUserId() {
        UserAccount account = saveCustomer(uniqueEmail());

        Authentication authentication = provider.authenticate(login(account.getEmail(), PASSWORD));

        assertThat(authentication.isAuthenticated()).isTrue();
        assertThat(authentication.getName()).isEqualTo(account.getId().toString());
        // Spring Security 7 records the authentication factor (password) as an authority too
        assertThat(authentication.getAuthorities()).extracting(GrantedAuthority::getAuthority)
                .containsExactlyInAnyOrder("ROLE_CUSTOMER", "FACTOR_PASSWORD");
    }

    @Test
    @DisplayName("Should ignore the letter case of the email")
    void authenticate_EmailInDifferentCase_Succeeds() {
        UserAccount account = saveCustomer(uniqueEmail());

        Authentication authentication = provider.authenticate(login(account.getEmail().toUpperCase(), PASSWORD));

        assertThat(authentication.getName()).isEqualTo(account.getId().toString());
    }

    @Test
    @DisplayName("Should reject a wrong password")
    void authenticate_WrongPassword_Fails() {
        UserAccount account = saveCustomer(uniqueEmail());

        assertThatThrownBy(() -> provider.authenticate(login(account.getEmail(), "wrong password")))
                .isInstanceOf(BadCredentialsException.class);
    }

    @Test
    @DisplayName("Should reject an unknown email the same way as a wrong password")
    void authenticate_UnknownEmail_FailsWithBadCredentials() {
        assertThatThrownBy(() -> provider.authenticate(login(uniqueEmail(), PASSWORD)))
                .isInstanceOf(BadCredentialsException.class);
    }

    @Test
    @DisplayName("Should reject a disabled account")
    void authenticate_DisabledAccount_Fails() {
        UserAccount account = saveCustomer(uniqueEmail());
        accounts.save(account.disable());

        assertThatThrownBy(() -> provider.authenticate(login(account.getEmail(), PASSWORD)))
                .isInstanceOf(DisabledException.class);
    }

    @Test
    @DisplayName("Should store passwords as bcrypt hashes")
    void passwordEncoder_UsesBcrypt() {
        assertThat(passwordEncoder.encode(PASSWORD)).startsWith("{bcrypt}");
    }

    private UserAccount saveCustomer(String email) {
        return accounts.save(UserAccount.newCustomer(email, passwordEncoder.encode(PASSWORD)));
    }

    private static UsernamePasswordAuthenticationToken login(String email, String password) {
        return UsernamePasswordAuthenticationToken.unauthenticated(email, password);
    }

    private static String uniqueEmail() {
        return "user-" + UUID.randomUUID() + "@example.com";
    }

}
