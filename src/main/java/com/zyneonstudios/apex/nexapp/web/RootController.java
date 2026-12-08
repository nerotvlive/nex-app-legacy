package com.zyneonstudios.apex.nexapp.web;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.zyneonstudios.apex.nexapp.main.NEXApplication;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.net.URI;
import java.nio.file.Path;
import java.util.Set;

@Controller
public class RootController implements WebMvcConfigurer {
    public static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        var resources = registry.addResourceHandler("/**");
        NEXApplication app = NEXApplication.getInstance();
        if (app != null && app.getUiPath() != null) {
            String directory = Path.of(app.getUiPath()).toAbsolutePath().normalize().toUri().toString();
            resources.addResourceLocations(directory.endsWith("/") ? directory : directory + "/");
        }
        resources.addResourceLocations("classpath:/static/");
    }

    @GetMapping({"/", "/dashboard", "/library", "/settings", "/downloads", "/discover", "/search", "/601"})
    public String application() {
        return "forward:/index.html";
    }

    /** Navigation policy for the optional legacy online UI and the local desktop frame. */
    public static boolean isAllowedRequest(String url) {
        if (url == null || url.isBlank() || "about:blank".equals(url)) return true;
        try {
            URI uri = URI.create(url);
            String host = uri.getHost();
            if (host == null) return false;
            if (LocalRequestFilter.isLocalHost(host)) return Set.of("http", "https").contains(uri.getScheme());
            return "https".equals(uri.getScheme()) && Set.of("zyneonstudios.com", "apex.zyneonstudios.com",
                    "zyneonstudios.github.io", "nerotvlive.github.io").contains(host);
        } catch (IllegalArgumentException ex) {
            return false;
        }
    }
}
