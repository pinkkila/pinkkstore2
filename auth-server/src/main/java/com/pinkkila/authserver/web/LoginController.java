package com.pinkkila.authserver.web;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * Shows the login page. Spring Security's form login handles {@code POST /login}.
 */
@Controller
class LoginController {

    @GetMapping("/login")
    String login() {
        return "login";
    }

}
