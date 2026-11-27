package com.ecommerce.controller;

import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class SesionController {
    @GetMapping("/api/csrf")
    public ResponseEntity<Token> csrf(CsrfToken csrfToken) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(new Token(csrfToken.getHeaderName(), csrfToken.getParameterName(), csrfToken.getToken()));
    }

    public record Token(String cabecera, String parametro, String token) {
    }
}
