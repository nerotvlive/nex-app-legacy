package com.zyneonstudios.apex.nexapp.search;

import com.google.gson.*;
import com.zyneonstudios.apex.nexapp.main.NEXApplication;
import com.zyneonstudios.apex.nexapp.search.curseforge.CurseForgeIntegration;
import com.zyneonstudios.apex.nexapp.search.zyndex.ZyndexSearch;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public final class PackCatalog {
    private static final String MODRINTH = "https://api.modrinth.com/v2/";
    private static final String CURSEFORGE = "https://api.curseforge.com/v1/";
    static final Gson JSON = new Gson();
    private static final int LIMIT = 20;
    private static final Map<String, CachedFacet> facets = new ConcurrentHashMap<>();
    private record CachedFacet(long at, List<Option> options) {}
    record Option(String value, String label) {}
    record Hit(String id, String name, String author, String summary, String image, String url, String downloads, String followers) {}
    record Page(List<Hit> hits, Integer next) {}
    record Release(String id, String name, String game) {}
    record Releases(List<Release> releases, Integer next) {}

    public static String value(JsonObject o, String key) {
        return o != null && o.has(key) && o.get(key).isJsonPrimitive() ? o.get(key).getAsString() : "";
    }

    static String enc(String s) { return URLEncoder.encode(s, StandardCharsets.UTF_8); }

    static JsonElement modrinth(String path) throws IOException {
        var connection = (HttpURLConnection) URI.create(MODRINTH + path).toURL().openConnection();
        connection.setRequestProperty("User-Agent", "ZyneonStudios/NEX-App (https://github.com/zyneonstudios)");
        connection.setConnectTimeout(8000);
        connection.setReadTimeout(20000);
        try {
            int status = connection.getResponseCode();
            if (status != 200) throw new IOException("Modrinth HTTP " + status);
            try (var reader = new InputStreamReader(connection.getInputStream(), StandardCharsets.UTF_8)) {
                return JsonParser.parseReader(reader);
            }
        } finally { connection.disconnect(); }
    }

    static JsonObject cf(String path, JsonObject body) throws IOException {
        return JsonParser.parseString(CurseForgeIntegration.request(URI.create(CURSEFORGE + path), body == null ? null : body.toString())).getAsJsonObject();
    }

    public static Object filters(String source, String field) throws IOException {
        String key = source + "/" + field;
        var cached = facets.get(key);
        if (cached != null && System.currentTimeMillis() - cached.at < 3600000) return cached.options;
        boolean mr = source.equals("modrinth");
        if (!mr && !source.equals("curseforge")) throw new IllegalArgumentException("Invalid filter source");
        String path = switch (field) {
            case "category" -> mr ? "tag/category" : "categories?gameId=432&classId=4471";
            case "loader" -> mr ? "tag/loader" : "minecraft/modloader?includeAll=true";
            case "game" -> mr ? "tag/game_version" : "minecraft/version";
            default -> throw new IllegalArgumentException("Unknown filter");
        };
        var options = new LinkedHashMap<String,String>();
        var rows = mr ? modrinth(path).getAsJsonArray() : cf(path, null).getAsJsonArray("data");
        for (var element : rows) {
            var o = element.getAsJsonObject();
            String label = value(o, "name"), id = label;
            if (field.equals("game")) {
                id = label = value(o, mr ? "version" : "versionString");
            } else if (mr && field.equals("category")) {
                if (!"modpack".equals(value(o, "project_type"))) continue;
                label = value(o,"header");
                label = label.isBlank() ? id : label + " · " + id;
            } else if (mr) {
                if (!o.getAsJsonArray("supported_project_types").contains(new JsonPrimitive("modpack"))) continue;
            } else if (field.equals("category")) {
                id = value(o, "id");
            } else {
                id = value(o, "type");
                if (id.isBlank() && label.toLowerCase(Locale.ROOT).startsWith("forge-")) id = "1";
                if (id.isBlank() || id.equals("0")) continue;
                label = switch (id) { case "1" -> "Forge"; case "2" -> "Cauldron"; case "3" -> "LiteLoader";
                    case "4" -> "Fabric"; case "5" -> "Quilt"; case "6" -> "NeoForge"; default -> label.split("-", 2)[0]; };
            }
            if (!id.isBlank()) options.putIfAbsent(id, label);
        }
        var result = options.entrySet().stream().map(e -> new Option(e.getKey(), e.getValue())).toList();
        if (!result.isEmpty()) facets.put(key, new CachedFacet(System.currentTimeMillis(), result));
        return result;
    }

    public static Page search(JsonObject q) throws IOException {
        String query = value(q,"query"), source = value(q,"source");
        int offset = Math.max(0, q.get("offset").getAsInt());
        String category = value(q,"category"), game = value(q,"game"), loader = value(q,"loader"), sort = value(q,"sort");
        var hits = new ArrayList<Hit>();
        if (source.equals("nex")) {
            var found = new ZyndexSearch(NEXApplication.getInstance().getNEX()).search(query);
            for (var item : found.stream().skip(offset).limit(LIMIT).toList()) {
                hits.add(new Hit(item.getId(), item.getName(), item.getAuthor(), item.getSummary(), item.getThumbnailUrl(), "", "", ""));
            }
            return new Page(hits, (long)offset + hits.size() < found.size() ? offset + hits.size() : null);
        }
        int total;
        if (source.equals("modrinth")) {
            var facets = new ArrayList<List<String>>();
            facets.add(List.of("project_type:modpack"));
            if (!category.isBlank()) facets.add(List.of("categories:"+category));
            if (!loader.isBlank()) facets.add(List.of("categories:"+loader));
            if (!game.isBlank()) facets.add(List.of("versions:"+game));
            String order = switch (sort) { case "updated" -> "updated"; case "downloads" -> "downloads"; default -> "relevance"; };
            var result = modrinth("search?limit="+LIMIT+"&offset="+offset+"&query="+enc(query)+"&index="+order+"&facets="+enc(JSON.toJson(facets))).getAsJsonObject();
            total = result.get("total_hits").getAsInt();
            for (var e : result.getAsJsonArray("hits")) {
                var o = e.getAsJsonObject();
                hits.add(new Hit(value(o,"project_id"),value(o,"title"),value(o,"author"),value(o,"description"),value(o,"icon_url"),
                        "https://modrinth.com/modpack/"+enc(value(o,"slug")),value(o,"downloads"),value(o,"follows")));
            }
        } else if (source.equals("curseforge")) {
            String order = switch (sort) { case "updated" -> "3"; case "downloads" -> "6"; default -> "2"; };
            String path = "mods/search?gameId=432&classId=4471&pageSize="+LIMIT+"&index="+offset+"&searchFilter="+enc(query)+"&sortOrder=desc&sortField="+order;
            if (!category.isBlank()) path += "&categoryId="+Integer.parseInt(category);
            if (!game.isBlank()) path += "&gameVersion="+enc(game);
            if (!loader.isBlank() && !game.isBlank()) path += "&modLoaderType="+Integer.parseInt(loader);
            var result = cf(path, null);
            total = Math.min(10000, result.getAsJsonObject("pagination").get("totalCount").getAsInt());
            for (var e : result.getAsJsonArray("data")) {
                var o = e.getAsJsonObject();
                var authors = o.getAsJsonArray("authors");
                String author = authors == null ? "" : String.join(", ", authors.asList().stream().map(a -> value(a.getAsJsonObject(), "name")).toList());
                hits.add(new Hit(value(o,"id"),value(o,"name"),author,value(o,"summary"),value(child(o,"logo"),"url"),
                        value(child(o,"links"),"websiteUrl"), value(o,"downloadCount"),""));
            }
        } else throw new IllegalArgumentException("Unknown search source");
        return new Page(hits, !hits.isEmpty() && (long)offset + hits.size() < total ? offset + hits.size() : null);
    }

    static JsonObject child(JsonObject parent,String key) {
        return parent.has(key) && parent.get(key).isJsonObject() ? parent.getAsJsonObject(key) : new JsonObject();
    }

    static String project(String id) {
        if (!id.matches("[A-Za-z0-9_-]{1,128}")) throw new IllegalArgumentException("Invalid project");
        return id;
    }

    public static Releases releases(JsonObject q) throws IOException {
        String source = value(q, "source"), id = value(q, "project"), game = value(q,"game"), loader = value(q,"loader");
        var releases = new ArrayList<Release>();
        if (source.equals("nex")) {
            var item = NEXApplication.getInstance().getNEX().getInstancesById().get(id);
            if (item == null) throw new IOException("NEX project unavailable");
            releases.add(new Release(item.getVersion(), item.getVersion(), item.getMinecraftVersion()));
        } else if (source.equals("modrinth")) {
            String path = "project/"+project(id)+"/version?";
            if (!game.isBlank()) path += "game_versions="+enc(JSON.toJson(List.of(game)))+"&";
            if (!loader.isBlank()) path += "loaders="+enc(JSON.toJson(List.of(loader)));
            for (var item : modrinth(path).getAsJsonArray()) {
                var o = item.getAsJsonObject();
                releases.add(new Release(value(o,"id"),value(o,"name"),join(o.getAsJsonArray("game_versions"))));
            }
        } else if (source.equals("curseforge")) {
            String path = "mods/"+Integer.parseInt(id)+"/files?pageSize=50";
            if (!game.isBlank()) path += "&gameVersion="+enc(game);
            if (!game.isBlank() && !loader.isBlank()) path += "&modLoaderType="+Integer.parseInt(loader);
            int offset = q.has("offset") ? Math.clamp(q.get("offset").getAsInt(), 0, 9999) : 0;
            var page = cf(path+"&index="+offset, null);
            var rows = page.getAsJsonArray("data");
            for (var item : rows) {
                var o = item.getAsJsonObject();
                if (!o.has("isAvailable") || o.get("isAvailable").getAsBoolean())
                    releases.add(new Release(value(o,"id"),value(o,"displayName"),join(o.getAsJsonArray("gameVersions"))));
            }
            int next = offset + rows.size();
            int total = Math.min(10000, page.getAsJsonObject("pagination").get("totalCount").getAsInt());
            return new Releases(releases, !rows.isEmpty() && next < total ? next : null);
        } else throw new IllegalArgumentException("Unknown project source");
        return new Releases(releases,null);
    }

    private static String join(JsonArray list) {
        return list == null ? "" : String.join(", ", list.asList().stream().map(JsonElement::getAsString).toList());
    }
}
