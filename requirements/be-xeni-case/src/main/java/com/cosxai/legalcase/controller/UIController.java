package com.cosxai.legalcase.controller;

import io.swagger.v3.oas.annotations.Hidden;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

/**
 * UI Controller for SPA routing support Handles all /api/legalcase/ui/** requests through
 * Spring Gateway and returns index.html to support browser refresh API calls go to
 * /api/legalcase/prompts etc. (handled by other controllers)
 */
@Controller
@RequestMapping({ "/api/legalcase/ui", "/ui" })
@Slf4j
@Hidden
@Tag(name = "UI", description = "SPA routing support")
public class UIController {

    /**
     * Handle all UI routes and return index.html This enables SPA routing with browser
     * refresh support
     */
    @GetMapping(value = { "", "/", "/**" }, produces = MediaType.TEXT_HTML_VALUE)
    @Operation(summary = "Serve SPA index.html",
            description = "Returns index.html for all UI routes to support SPA routing with browser refresh")
    public ResponseEntity<String> serveUI() {
        try {
            log.debug("Serving UI index.html for SPA routing");

            // Load index.html from static resources
            Resource resource = new ClassPathResource("static/index.html");

            if (!resource.exists()) {
                log.error("index.html not found in static resources");
                return ResponseEntity.notFound().build();
            }

            // Read file content
            String content = new String(resource.getInputStream().readAllBytes(), StandardCharsets.UTF_8);

            return ResponseEntity.ok().contentType(MediaType.TEXT_HTML).body(content);

        }
        catch (IOException e) {
            log.error("Failed to load index.html", e);
            return ResponseEntity.internalServerError()
                .body("<html><body><h1>Error loading application</h1></body></html>");
        }
    }

}