package tn.esprit.eventservice.controller;

import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/events")
public class HelloController {

    @GetMapping("/hello")
    public String hello() {
        return "Hello from Event Service";
    }
}
