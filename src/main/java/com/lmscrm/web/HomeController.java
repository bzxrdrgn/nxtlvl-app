package com.lmscrm.web;

import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class HomeController {

    @GetMapping("/login")
    public String login() { return "login"; }

    /** Sends each role to its own side of the platform. */
    @GetMapping("/")
    public String home(Authentication auth) {
        boolean admin = auth.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("ROLE_ADMIN"));
        boolean teacher = auth.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("ROLE_TEACHER"));
        return admin ? "redirect:/admin" : teacher ? "redirect:/teacher" : "redirect:/student";
    }
}
