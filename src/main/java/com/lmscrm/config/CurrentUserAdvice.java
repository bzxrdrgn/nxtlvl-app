package com.lmscrm.config;

import com.lmscrm.domain.AppUser;
import com.lmscrm.repository.AppUserRepository;
import org.springframework.security.core.Authentication;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

/** Makes the signed-in user available to every page as ${me}. */
@ControllerAdvice
public class CurrentUserAdvice {

    private final AppUserRepository users;

    public CurrentUserAdvice(AppUserRepository users) { this.users = users; }

    @ModelAttribute("me")
    public AppUser me(Authentication auth) {
        if (auth == null || auth instanceof AnonymousAuthenticationToken) return null;
        return users.findByEmailIgnoreCase(auth.getName()).orElse(null);
    }
}
