package com.lmscrm.web;

import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import jakarta.servlet.http.HttpServletRequest;

@ControllerAdvice
public class GlobalErrors {

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public String tooBig(HttpServletRequest req, RedirectAttributes ra) {
        ra.addFlashAttribute("error", "That file is too large. The upload limit is set in application.properties.");
        String back = req.getHeader("Referer");
        return "redirect:" + (back == null ? "/" : back);
    }
}
