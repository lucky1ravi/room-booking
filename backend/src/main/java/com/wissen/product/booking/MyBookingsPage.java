package com.wissen.product.booking;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/** Sends the address of the My bookings screen to the app, which then asks for the data. */
@Controller
class MyBookingsPage {

    @GetMapping("/my-bookings")
    String page() {
        return "forward:/index.html";
    }
}
