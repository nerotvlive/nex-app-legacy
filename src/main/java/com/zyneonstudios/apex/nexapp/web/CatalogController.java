package com.zyneonstudios.apex.nexapp.web;

import com.fasterxml.jackson.databind.JsonNode;
import com.zyneonstudios.apex.nexapp.search.CatalogInstall;
import com.zyneonstudios.apex.nexapp.search.CatalogSearch;
import org.springframework.web.bind.annotation.*;
import java.io.IOException;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/catalog")
public class CatalogController {
    @GetMapping("/search")
    public CatalogSearch.Results search(@RequestParam(name="source", defaultValue="combined") String source,
            @RequestParam(name="type", defaultValue="modpack") String type, @RequestParam(name="q", defaultValue="") String query,
            @RequestParam(name="sort", defaultValue="relevance") String sort, @RequestParam(name="page", defaultValue="0") int page,
            @RequestParam(name="limit", defaultValue="12") int limit, @RequestParam(name="versions", defaultValue="") List<String> versions,
            @RequestParam(name="loaders", defaultValue="") List<String> loaders, @RequestParam(name="categories", defaultValue="") List<String> categories,
            @RequestParam(name="environments", defaultValue="") List<String> environments) {
        return CatalogSearch.search(new CatalogSearch.Query(source, type, query, sort, versions, loaders, categories, environments, page, limit));
    }

    @GetMapping("/versions")
    public JsonNode versions() { return CatalogSearch.versions(); }

    @GetMapping("/categories")
    public List<CatalogSearch.Option> categories(@RequestParam("source") String source, @RequestParam("type") String type) {
        return CatalogSearch.categories(source, type);
    }

    @GetMapping("/releases")
    public CatalogInstall.Releases releases(@RequestParam("source") String source, @RequestParam("id") String id,
            @RequestParam("type") String type, @RequestParam(name="instance", required=false) String target,
            @RequestParam(name="page", defaultValue="0") int page,
            @RequestParam(name="versions", defaultValue="") List<String> versions,
            @RequestParam(name="loaders", defaultValue="") List<String> loaders) {
        return CatalogInstall.releases(source, id, type, target, page, versions, loaders);
    }

    @PostMapping("/install")
    public Map<String,String> install(@RequestBody CatalogInstall.Install install) throws IOException {
        return Map.of("message", CatalogInstall.install(install));
    }
}
