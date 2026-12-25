package com.wissen.product.auth;

import com.wissen.product.account.Account;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
class SignInController {

    private final SignInLimit limit;
    private final SignInService signIn;
    private final SignedInSessions sessions;

    /** Takes a form. A missing field is a wrong one. */
    @PostMapping(path = "/api/sign-in", consumes = MediaType.APPLICATION_FORM_URLENCODED_VALUE)
    void signIn(@RequestParam(defaultValue = "") String email,
            @RequestParam(defaultValue = "") String password,
            HttpServletRequest request, HttpServletResponse response) {
        limit.count(request);
        Account account = signIn.checkPassword(email, password);
        sessions.open(account, request, response);
    }
}
