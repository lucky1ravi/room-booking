package com.wissen.product.account;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/** The People screen's own address answers with the app's one page, which holds no data. */
@Controller
class PeoplePage {

    @GetMapping("/people")
    String page() {
        return "forward:/index.html";
    }
}
