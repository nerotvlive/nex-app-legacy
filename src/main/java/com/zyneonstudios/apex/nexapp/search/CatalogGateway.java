package com.zyneonstudios.apex.nexapp.search;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.zyneonstudios.apex.nexapp.search.curseforge.CurseForgeIntegration;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.StreamSupport;

final class CatalogGateway {
    static final ObjectMapper JSON = new ObjectMapper();
    static final Map<String, Integer> CLASSES = Map.of("mod", 6, "modpack", 4471, "resourcepack", 12, "shader", 6552);
    static final Map<String, Integer> LOADERS = Map.of("forge", 1, "fabric", 4, "quilt", 5, "neoforge", 6);
    private static final HttpClient CLIENT = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).build();

    static JsonNode read(String source, String endpoint, Map<String, ?> params) {
        String query = params.entrySet().stream().map(p -> encode(p.getKey()) + "=" + encode(p.getValue().toString()))
                .collect(Collectors.joining("&"));
        String path = endpoint + (query.isEmpty() ? "" : "?" + query);
        try {
            if (source.equals("curseforge")) {
                if (!CurseForgeIntegration.isConfigured()) {
                    throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "CurseForge requires a configured API key (CURSEFORGE_API_KEY).");
                }
                String body = CurseForgeIntegration.accessAPI("https://api.curseforge.com/v1/" + path);
                if (body == null) throw new IOException("CurseForge request failed");
                return JSON.readTree(body);
            }
            HttpRequest request = HttpRequest.newBuilder(URI.create("https://api.modrinth.com/v2/" + path))
                    .timeout(Duration.ofSeconds(20)).header("User-Agent", "ZyneonStudios/NEX-App (desktop launcher)").GET().build();
            var response = CLIENT.send(request, HttpResponse.BodyHandlers.ofInputStream());
            try (var body = response.body()) {
                if (response.statusCode() != 200) throw new IOException("HTTP " + response.statusCode());
                return JSON.readTree(body);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw unavailable(source);
        } catch (IOException e) {
            throw unavailable(source);
        }
    }

    static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    static List<String> strings(JsonNode array, String field) {
        return StreamSupport.stream(array.spliterator(), false)
                .map(n -> field == null ? n.asText() : n.path(field).asText()).filter(s -> !s.isBlank()).toList();
    }

    static void validateId(String source, String id) {
        if (id == null || !switch (source) {
            case "curseforge" -> id.matches("[1-9][0-9]{0,8}");
            case "modrinth" -> id.matches("[A-Za-z0-9]{1,32}");
            case "nex" -> !id.isBlank() && id.length() <= 256;
            default -> false;
        }) throw bad("Invalid project or file identifier.");
    }

    static ResponseStatusException bad(String reason) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, reason);
    }

    static ResponseStatusException unavailable(String source) {
        return new ResponseStatusException(HttpStatus.BAD_GATEWAY, source + " is unavailable. Try again later.");
    }
}
