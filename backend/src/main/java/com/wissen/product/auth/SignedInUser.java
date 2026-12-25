package com.wissen.product.auth;

import com.wissen.product.account.Role;
import java.io.Serializable;
import java.security.Principal;

/**
 * Who is signed in. Controllers get it with @AuthenticationPrincipal. The password
 * version is the one at sign-in: a new password ends the session.
 */
public record SignedInUser(long id, Role role, int passwordVersion)
        implements Principal, Serializable {

    @Override
    public String getName() {
        return Long.toString(id);
    }
}
