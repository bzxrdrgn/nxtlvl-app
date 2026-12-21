package com.lmscrm.web.admin;

import com.lmscrm.domain.AppUser;
import com.lmscrm.repository.AppUserRepository;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;

@Controller
@RequestMapping("/admin/account")
public class AdminAccountController {

    private final AppUserRepository users;
    private final PasswordEncoder encoder;

    public AdminAccountController(AppUserRepository users, PasswordEncoder encoder) {
        this.users = users;
        this.encoder = encoder;
    }

    @GetMapping
    public String page() { return "admin/account"; }

    @PostMapping("/password")
    public String changePassword(Authentication auth, @RequestParam String current, @RequestParam String next,
                                 RedirectAttributes ra) {
        AppUser me = users.findByEmailIgnoreCase(auth.getName()).orElseThrow();
        if (!encoder.matches(current, me.getPasswordHash())) {
            ra.addFlashAttribute("error", "Your current password is not correct.");
        } else if (next == null || next.length() < 8) {
            ra.addFlashAttribute("error", "Admin passwords must be at least 8 characters.");
        } else {
            me.setPasswordHash(encoder.encode(next));
            users.save(me);
            ra.addFlashAttribute("success", "Password changed.");
        }
        return "redirect:/admin/account";
    }

    /** Changes the sign-in email (the admin's username). Signs out so the new email takes effect. */
    @PostMapping("/email")
    public String changeEmail(Authentication auth, @RequestParam String email, @RequestParam String current,
                              HttpServletRequest request, RedirectAttributes ra) throws ServletException {
        AppUser me = users.findByEmailIgnoreCase(auth.getName()).orElseThrow();
        String next = email == null ? "" : email.trim().toLowerCase();
        if (!encoder.matches(current, me.getPasswordHash())) {
            ra.addFlashAttribute("error", "Your current password is not correct.");
        } else if (!next.matches("[^@\\s]+@[^@\\s]+\\.[^@\\s]+")) {
            ra.addFlashAttribute("error", "Please enter a valid email address.");
        } else if (next.equals(me.getEmail())) {
            ra.addFlashAttribute("error", "That is already your sign-in email.");
        } else if (users.existsByEmailIgnoreCase(next)) {
            ra.addFlashAttribute("error", "Another account already uses that email.");
        } else {
            me.setEmail(next);
            users.save(me);
            request.logout();
            return "redirect:/login?emailChanged";
        }
        return "redirect:/admin/account";
    }
}
