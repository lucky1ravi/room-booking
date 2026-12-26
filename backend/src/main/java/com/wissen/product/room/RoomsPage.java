package com.wissen.product.room;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/** The Manage rooms screen's own address answers with the app's one page, which holds no data. */
@Controller
class RoomsPage {

    @GetMapping("/rooms")
    String page() {
        return "forward:/index.html";
    }
}
