package com.zyneonstudios.apex.nexapp.search.zyndex;

import com.zyneonstudios.nexus.index.Index;
import com.zyneonstudios.nexus.index.ReadableZyndex;
import com.zyneonstudios.nexus.instance.ReadableZynstance;

import java.util.ArrayList;

public class ZyndexSearch {

    private final ArrayList<ReadableZynstance> instances;
    private ArrayList<ReadableZynstance> cachedResults = null;
    private String cachedSearchTerm = null;

    public ZyndexSearch(String zyndexUrl) {
        instances = new ReadableZyndex(zyndexUrl).getInstances();
    }

    public ZyndexSearch(Index zyndex) {
        instances = zyndex.getInstances();
    }

    @SuppressWarnings("all")
    public ArrayList<ReadableZynstance> search(String searchTerm) {
        cachedSearchTerm = searchTerm;
        String query = searchTerm.strip().toLowerCase(java.util.Locale.ROOT);
        ArrayList<ReadableZynstance> results = new ArrayList<>();
        for (var instance : instances) {
            boolean exactId = searchTerm.equals(instance.getId());
            if (Boolean.TRUE.equals(instance.isHidden()) && !exactId) continue;
            String text = String.join(" ", java.util.Objects.toString(instance.getName(), ""),
                    java.util.Objects.toString(instance.getAuthors(), ""), java.util.Objects.toString(instance.getSummary(), ""),
                    java.util.Objects.toString(instance.getTags(), ""));
            if (exactId || text.toLowerCase(java.util.Locale.ROOT).contains(query)) results.add(instance);
        }
        cachedResults = results;
        return cachedResults;
    }

    public ArrayList<ReadableZynstance> getCachedResults() {
        return cachedResults;
    }

    public String getCachedSearchTerm() {
        return cachedSearchTerm;
    }

}
