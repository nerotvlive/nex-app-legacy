package com.zyneonstudios.apex.nexapp.web;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.awt.Desktop;
import java.io.IOException;
import java.net.URI;

@RestController
@RequestMapping("/api/window")
public class WindowController {
    public record Link(String url) {}

    public static URI externalLink(String url) {
        URI uri = URI.create(url);
        if (!("https".equalsIgnoreCase(uri.getScheme()) || "http".equalsIgnoreCase(uri.getScheme())) || uri.getHost() == null) {
            throw new IllegalArgumentException("Expected an HTTP or HTTPS link");
        }
        return uri;
    }

    @PostMapping("/open-link")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void openLink(@RequestBody Link link) throws IOException {
        if (link.url() == null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Missing URL");
        try {
            Desktop.getDesktop().browse(externalLink(link.url()));
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid link");
        }
    }
}
