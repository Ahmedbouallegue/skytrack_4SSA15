package tn.esprit.eventservice.controller;

import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@SecurityRequirement(name = "bearerAuth")
@RequestMapping("/api/events")
public class HelloController {

    @PreAuthorize("hasAnyRole('ADMIN', 'USER')")
    @GetMapping("/hello")
    public String hello() {
        return "Hello from Event Service";
    }
}
