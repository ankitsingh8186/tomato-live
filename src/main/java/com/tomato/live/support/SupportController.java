package com.tomato.live.support;

import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/support")
public class SupportController {
    private final SupportService support;
    public SupportController(SupportService support) { this.support = support; }
    @PostMapping("/ask")
    public SupportResponse ask(@Valid @RequestBody SupportRequest request) { return support.ask(request); }
}
