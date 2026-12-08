package com.zyneonstudios.apex.nexapp.search;

import com.fasterxml.jackson.databind.JsonNode;
import com.zyneonstudios.apex.nexapp.main.NEXApplication;
import com.zyneonstudios.apex.nexapp.search.curseforge.CurseForgeIntegration;
import com.zyneonstudios.apex.nexapp.search.zyndex.ZyndexSearch;
import com.zyneonstudios.nexus.instance.Instance;
import com.zyneonstudios.nexus.index.ReadableZyndex;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import static com.zyneonstudios.apex.nexapp.search.CatalogGateway.*;

public final class CatalogSearch {
    public record Project(String source, String id, String type, String title, String author, String summary,
                          String icon, String url, Long downloads, List<String> tags) {}
    public record Results(List<Project> items, boolean more, List<String> warnings) {}
    public record Option(String value, String label) {}
    public record Query(String source, String type, String q, String sort, List<String> versions, List<String> loaders,
                        List<String> categories, List<String> environments, int page, int limit) {}
    private record CachedCategories(long expires, List<Option> items) {}
    private static final Map<String, CachedCategories> CATEGORY_CACHE = new ConcurrentHashMap<>();

    public static Results search(Query q) {
        if (!CLASSES.containsKey(q.type) || !List.of("combined", "modrinth", "curseforge", "nex").contains(q.source)
                || !List.of("downloads", "updated", "relevance").contains(q.sort)
                || q.page < 0 || q.page > 9999 || q.limit < 1 || q.limit > 48 || q.q.length() > 300)
            throw bad("Invalid search options.");
        if (!LOADERS.keySet().containsAll(q.loaders) || q.categories.size() > 10 || q.versions.size() > 4)
            throw bad("Choose up to four game versions and ten categories.");
        if (!q.source.equals("combined")) return single(q.source, q);
        var providers = enabledProviders(q.type);
        if (providers.isEmpty()) return new Results(List.of(), false, List.of("Enable a search provider for this resource type in Settings."));

        var tasks = providers.stream().map(source -> CompletableFuture.supplyAsync(() -> combinedPage(source, q))
                .exceptionally(e -> new Results(List.of(), false, List.of(source.equals("curseforge") && !CurseForgeIntegration.isConfigured()
                        ? "CurseForge requires a configured API key (CURSEFORGE_API_KEY)." : source + " is unavailable.")))).toList();
        var pages = tasks.stream().map(CompletableFuture::join).toList();
        List<Project> items = new ArrayList<>();
        for (int i = 0; i < q.limit; i++)
            for (var page : pages) if (i < page.items.size()) items.add(page.items.get(i));
        return new Results(items, pages.stream().anyMatch(Results::more), pages.stream().flatMap(p -> p.warnings.stream()).toList());
    }

    private static List<String> enabledProviders(String type) {
        var settings = NEXApplication.getInstance().getLocalSettings();
        List<String> providers = new ArrayList<>();
        if (settings.isDiscoverSearchNEX() && type.equals("modpack")) providers.add("nex");
        if (settings.isDiscoverSearchModrinth()) providers.add("modrinth");
        if (settings.isDiscoverSearchCurseForge()) providers.add("curseforge");
        return providers;
    }

    private static String categoryKey(Option o) {
        return o.label.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]+", "-");
    }

    private static Results combinedPage(String source, Query q) {
        if (q.categories.isEmpty()) return single(source, q);
        var mapped = categories(source, q.type).stream().filter(c -> q.categories.contains(categoryKey(c))).map(Option::value).toList();
        if (mapped.isEmpty()) return new Results(List.of(), false, List.of());
        return single(source, new Query(source, q.type, q.q, q.sort, q.versions, q.loaders, mapped, q.environments, q.page, q.limit));
    }

    private static Results single(String source, Query q) {
        int offset = q.page * q.limit;
        if (source.equals("nex")) {
            if (!q.type.equals("modpack")) return new Results(List.of(), false, List.of());
            var matches = new ZyndexSearch(index()).search(q.q).stream()
                    .filter(p -> q.versions.isEmpty() || q.versions.contains(p.getMinecraftVersion()))
                    .filter(p -> q.loaders.isEmpty() || q.loaders.contains(loader(p)))
                    .filter(p -> q.categories.isEmpty() || !Collections.disjoint(q.categories, p.getTags())).toList();
            return new Results(matches.stream().skip(offset).limit(q.limit).map(p -> new Project("nex", p.getId(),
                    "modpack", p.getName(), p.getAuthor(), p.getSummary(), p.getThumbnailUrl(), null, null, p.getTags())).toList(),
                    offset + q.limit < matches.size(), List.of());
        }
        Map<String, Object> params = new LinkedHashMap<>();
        List<Project> items = new ArrayList<>();
        if (source.equals("curseforge")) {
            if (offset >= 10000) return new Results(List.of(), false, List.of());
            params.put("gameId", 432);
            params.put("classId", CLASSES.get(q.type));
            params.put("searchFilter", q.q);
            params.put("sortOrder", "desc");
            params.put("sortField", switch (q.sort) { case "downloads" -> 6; case "updated" -> 3; default -> 2; });
            params.put("pageSize", Math.min(q.limit, 10000 - offset));
            params.put("index", offset);
            if (!q.versions.isEmpty()) params.put("gameVersions", JSON.valueToTree(q.versions));
            if (!q.loaders.isEmpty()) params.put("modLoaderTypes", JSON.valueToTree(q.loaders.stream().map(LOADERS::get).toList()));
            if (!q.categories.isEmpty()) {
                if (q.categories.stream().anyMatch(s -> !s.matches("[0-9]{1,9}"))) throw bad("Invalid CurseForge category.");
                params.put("categoryIds", JSON.valueToTree(q.categories.stream().map(Integer::parseInt).toList()));
            }
            JsonNode result = read(source, "mods/search", params);
            for (var p : result.path("data"))
                items.add(new Project(source, p.path("id").asText(), q.type, p.path("name").asText(),
                        String.join(", ", strings(p.path("authors"), "name")), p.path("summary").asText(),
                        p.path("logo").path("thumbnailUrl").asText(), p.path("links").path("websiteUrl").asText(),
                        p.path("downloadCount").asLong(), strings(p.path("categories"), "name")));
            return new Results(items, !items.isEmpty() && offset + items.size() < Math.min(10000, result.path("pagination").path("totalCount").asInt()), List.of());
        }
        var facets = JSON.createArrayNode();
        facets.addArray().add("project_type:" + q.type);
        addFacets(facets, "versions", q.versions);
        addFacets(facets, "categories", q.loaders);
        addFacets(facets, "categories", q.categories);
        addFacets(facets, "environment", q.environments);
        var result = read(source, "search", Map.of("facets", facets, "offset", offset, "limit", q.limit, "index", q.sort, "query", q.q));
        for (var p : result.path("hits"))
            items.add(new Project(source, p.path("project_id").asText(), q.type, p.path("title").asText(), p.path("author").asText(),
                    p.path("description").asText(), p.path("icon_url").asText(""), "https://modrinth.com/" + q.type + "/" + p.path("slug").asText(),
                    p.path("downloads").asLong(), strings(p.path("categories"), null)));
        return new Results(items, !items.isEmpty() && offset + items.size() < result.path("total_hits").asInt(), List.of());
    }

    private static void addFacets(com.fasterxml.jackson.databind.node.ArrayNode facets, String key, List<String> values) {
        if (values.isEmpty()) return;
        var group = facets.addArray();
        values.forEach(v -> group.add(key + ":" + v));
    }

    static ReadableZyndex index() {
        var index = NEXApplication.getInstance().getNEX();
        if (index == null) throw unavailable("NEX");
        return index;
    }

    static String loader(Instance p) {
        if (p.getFabricVersion() != null) return "fabric";
        if (p.getNeoForgeVersion() != null) return "neoforge";
        if (p.getForgeVersion() != null) return "forge";
        if (p.getQuiltVersion() != null) return "quilt";
        return "vanilla";
    }

    public static List<Option> categories(String source, String type) {
        if (!CLASSES.containsKey(type)) throw bad("Invalid resource type.");
        if (source.equals("combined")) {
            var combined = new TreeMap<String, Option>();
            var tasks = enabledProviders(type).stream().map(s -> CompletableFuture.supplyAsync(() -> categories(s, type))
                    .exceptionally(e -> List.of())).toList();
            for (var task : tasks) for (Option o : task.join())
                combined.putIfAbsent(categoryKey(o), new Option(categoryKey(o), o.label));
            return List.copyOf(combined.values());
        }
        String cacheKey = source + "/" + type;
        var cached = CATEGORY_CACHE.get(cacheKey);
        if (cached != null && System.currentTimeMillis() < cached.expires) return cached.items;
        List<Option> result = new ArrayList<>();
        switch (source) {
            case "nex" -> new ZyndexSearch(index()).search("").stream().flatMap(p -> p.getTags().stream()).distinct()
                    .forEach(t -> result.add(new Option(t, t)));
            case "curseforge" -> {
                for (var c : read(source, "categories", Map.of("gameId", 432, "classId", CLASSES.get(type))).path("data"))
                    if (!c.path("isClass").asBoolean()) result.add(new Option(c.path("id").asText(), c.path("name").asText()));
            }
            case "modrinth" -> {
                for (var c : read(source, "tag/category", Map.of()))
                    if (type.equals(c.path("project_type").asText())) result.add(new Option(c.path("name").asText(), c.path("name").asText()));
            }
            default -> throw bad("Invalid search provider.");
        }
        result.sort(Comparator.comparing(Option::label, String.CASE_INSENSITIVE_ORDER));
        var items = List.copyOf(result);
        CATEGORY_CACHE.put(cacheKey, new CachedCategories(System.currentTimeMillis() + 600_000, items));
        return items;
    }

    public static JsonNode versions() {
        return read("modrinth", "tag/game_version", Map.of());
    }
}
