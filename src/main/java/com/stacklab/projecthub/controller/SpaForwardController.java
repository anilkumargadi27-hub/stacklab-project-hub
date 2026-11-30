package com.stacklab.projecthub.controller;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class SpaForwardController {

    @GetMapping({
            "/",
            "/login",
            "/register",
            "/projects",
            "/projects/{id}",
            "/tasks",
            "/tasks/{id}",
            "/notifications",
            "/activity",
            "/analytics",
            "/admin",
            "/admin/users"
    })
    public String forwardSpa() {
        return "forward:/index.html";
    }
}
