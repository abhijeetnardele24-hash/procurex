package com.procurex.common.web;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * Controller to forward all client-side Single-Page Application (SPA) routes
 * to /index.html so React Router can handle client routing upon direct access or page refresh.
 */
@Controller
public class SpaForwardController {

    @GetMapping(value = {
        "/login",
        "/mfa-challenge",
        "/forgot-password",
        "/reset-password",
        "/accept-invitation",
        "/vendor-register",
        "/not-authorized",
        "/auth/**",
        "/requisitions",
        "/requisitions/**",
        "/rfqs",
        "/rfqs/**",
        "/quotations",
        "/quotations/**",
        "/orders",
        "/orders/**",
        "/approvals",
        "/approvals/**",
        "/vendors",
        "/vendors/**",
        "/catalog",
        "/catalog/**",
        "/organization",
        "/organization/**",
        "/audit",
        "/audit/**",
        "/reports",
        "/reports/**",
        "/security",
        "/security/**",
        "/admin/data",
        "/admin/data/**"
    })
    public String forwardSpaRoutes() {
        return "forward:/index.html";
    }
}
