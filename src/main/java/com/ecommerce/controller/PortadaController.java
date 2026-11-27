package com.ecommerce.controller;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class PortadaController {
    @GetMapping("/admin")
    public String administracion() {
        return "forward:/index.html";
    }

    @GetMapping("/cliente")
    public String cliente() {
        return "forward:/portal/index.html";
    }
}
