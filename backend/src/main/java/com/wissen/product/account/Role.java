package com.wissen.product.account;

import java.util.Locale;

public enum Role {
    STAFF,
    MANAGER;

    /** The word that the database and the screens use. */
    public String value() {
        return name().toLowerCase(Locale.ROOT);
    }

    static Role of(String value) {
        return valueOf(value.toUpperCase(Locale.ROOT));
    }
}
