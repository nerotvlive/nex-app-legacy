package com.zyneonstudios.apex.nexapp.web;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.net.URI;
import java.util.Set;

@Component
public class LocalRequestFilter extends OncePerRequestFilter {
    static boolean isLocalHost(String host) {
        return host != null && Set.of("localhost", "127.0.0.1", "[::1]", "[0:0:0:0:0:0:0:1]").contains(host.toLowerCase(java.util.Locale.ROOT));
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        boolean allowed = isLocalHost(request.getServerName());
        if (allowed && request.getRequestURI().startsWith("/api/")) {
            String origin = request.getHeader("Origin");
            if (origin != null) {
                try {
                    URI source = URI.create(origin);
                    allowed = "http".equals(source.getScheme()) && request.getServerName().equalsIgnoreCase(source.getHost())
                            && request.getServerPort() == (source.getPort() < 0 ? 80 : source.getPort());
                } catch (IllegalArgumentException ex) {
                    allowed = false;
                }
            }
            if (!Set.of("GET", "HEAD").contains(request.getMethod())) {
                allowed &= "webview".equals(request.getHeader("X-NEX-Client"));
            }
            response.setHeader("Cache-Control", "no-store");
        }
        if (!allowed) {
            response.sendError(HttpServletResponse.SC_FORBIDDEN);
            return;
        }
        response.setHeader("X-Content-Type-Options", "nosniff");
        response.setHeader("X-Frame-Options", "DENY");
        chain.doFilter(request, response);
    }
}
