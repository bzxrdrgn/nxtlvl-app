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

    /** "/admin" or "/teacher": the shared LMS pages (course builder, grading) link within the side they were opened from. */
    @ModelAttribute("base")
    public String base(jakarta.servlet.http.HttpServletRequest request) {
        String path = request.getRequestURI().substring(request.getContextPath().length());
        return path.startsWith("/teacher") ? "/teacher" : "/admin";
    }

    /** Breadcrumb trail from the page's address; pages inside a course replace it with a fuller one. */
    @ModelAttribute("crumbs")
    public java.util.List<com.lmscrm.web.Crumbs.Crumb> crumbs(jakarta.servlet.http.HttpServletRequest request) {
        return com.lmscrm.web.Crumbs.forPath(request.getRequestURI().substring(request.getContextPath().length()));
    }

    @ModelAttribute("me")
    public AppUser me(Authentication auth) {
        if (auth == null || auth instanceof AnonymousAuthenticationToken) return null;
        return users.findByEmailIgnoreCase(auth.getName()).orElse(null);
    }
}
