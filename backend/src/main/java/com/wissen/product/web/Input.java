package com.wissen.product.web;

import org.springframework.http.HttpStatus;

/** Checks on what a person typed. */
public final class Input {

    private Input() {
    }

    /** A text that must be there, without the spaces around it. "what" names it in the refusal. */
    public static String text(String given, String what, int longest) {
        String text = given == null ? "" : given.strip();
        // The database can't take a zero byte.
        if (text.isEmpty() || text.indexOf('\0') >= 0) {
            throw new AppException(HttpStatus.BAD_REQUEST, "Enter the " + what + ".");
        }
        if (text.codePointCount(0, text.length()) > longest) {
            throw new AppException(HttpStatus.BAD_REQUEST,
                    "The " + what + " can have at most " + longest + " characters.");
        }
        return text;
    }
}
