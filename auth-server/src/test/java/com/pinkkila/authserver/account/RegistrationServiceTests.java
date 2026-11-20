package com.pinkkila.authserver.account;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("Registration service")
class RegistrationServiceTests {

    @Mock
    private UserAccountRepository accounts;

    @Mock
    private PasswordEncoder passwordEncoder;

    @InjectMocks
    private RegistrationService registrationService;

    @Test
    @DisplayName("Should reject an email that already has an account without saving anything")
    void registerCustomer_ExistingEmail_Throws() {
        when(accounts.existsByEmail("alice@example.com")).thenReturn(true);

        assertThatThrownBy(() -> registrationService.registerCustomer(" Alice@Example.com", "password"))
                .isInstanceOf(EmailAlreadyRegisteredException.class);
        verify(accounts, never()).save(any());
    }

    @Test
    @DisplayName("Should turn a duplicate key from a parallel sign-up into the same error")
    void registerCustomer_ParallelSignUpWithSameEmail_Throws() {
        when(accounts.existsByEmail("alice@example.com")).thenReturn(false);
        when(passwordEncoder.encode(anyString())).thenReturn("{bcrypt}hash");
        when(accounts.save(any())).thenThrow(new DuplicateKeyException("user_account_email_uk"));

        assertThatThrownBy(() -> registrationService.registerCustomer("alice@example.com", "password"))
                .isInstanceOf(EmailAlreadyRegisteredException.class);
    }

}
