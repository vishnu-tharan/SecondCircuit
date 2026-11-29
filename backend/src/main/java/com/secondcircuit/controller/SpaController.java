package com.secondcircuit.controller;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class SpaController {

    @GetMapping({"/", "/{page:^(?!api$|assets$|error$|login$|logout$)[a-zA-Z0-9_-]+}",
            "/{page:^(?!api$|assets$|error$|login$|logout$)[a-zA-Z0-9_-]+}/{*path}"})
    public String home() {
        return "forward:/index.html";
    }
}
