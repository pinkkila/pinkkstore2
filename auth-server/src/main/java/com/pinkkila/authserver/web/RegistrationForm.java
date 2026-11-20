package com.pinkkila.authserver.web;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

/**
 * The sign-up form. Password rules follow NIST SP 800-63B: length matters, composition rules ("must contain a digit")
 * don't. That the two passwords match is checked in {@link RegistrationController}.
 */
@Getter
@Setter
public class RegistrationForm {

    @NotBlank(message = "Enter your email address.")
    @Email(message = "Enter a valid email address.")
    @Size(max = 254, message = "The email address is too long.")
    private String email;

    @NotNull(message = "Enter a password.")
    @Size(min = 12, max = 128, message = "Use 12 to 128 characters.")
    private String password;

    private String passwordConfirmation;

}
