package com.pinkkila.authserver.web;

import com.pinkkila.authserver.account.EmailAlreadyRegisteredException;
import com.pinkkila.authserver.account.RegistrationService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.WebDataBinder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.InitBinder;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;

import java.util.Objects;

/**
 * Sign-up for customers. After signing up, the user signs in on the login page. If they came from the store, the
 * saved authorization request is still in their session, so signing in takes them straight back to the store.
 */
@Controller
@RequiredArgsConstructor
class RegistrationController {

    static final String FORM = "registrationForm";

    private final RegistrationService registrationService;

    /**
     * Only these fields can be bound, so a request can never set anything else, such as a role.
     */
    @InitBinder(FORM)
    void allowOnlyFormFields(WebDataBinder binder) {
        binder.setAllowedFields("email", "password", "passwordConfirmation");
    }

    @GetMapping("/register")
    String form(@ModelAttribute(FORM) RegistrationForm form) {
        return "register";
    }

    @PostMapping("/register")
    String register(@Valid @ModelAttribute(FORM) RegistrationForm form, BindingResult result) {
        if (!result.hasFieldErrors("password")
                && !Objects.equals(form.getPassword(), form.getPasswordConfirmation())) {
            result.rejectValue("passwordConfirmation", "mismatch", "The passwords don't match.");
        }
        if (result.hasErrors()) {
            return "register";
        }
        try {
            registrationService.registerCustomer(form.getEmail(), form.getPassword());
        } catch (EmailAlreadyRegisteredException ex) {
            // A known trade-off: this tells a visitor that the email has an account (see the README)
            result.rejectValue("email", "taken", "An account with this email already exists.");
            return "register";
        }
        return "redirect:/login?registered";
    }

}
