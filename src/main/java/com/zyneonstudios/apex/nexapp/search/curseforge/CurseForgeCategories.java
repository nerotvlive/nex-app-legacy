package com.zyneonstudios.apex.nexapp.search.curseforge;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.zyneonstudios.apex.nexapp.main.NEXApplication;

import java.util.HashMap;
import java.util.Map;

public class CurseForgeCategories {

    private static HashMap<Integer, String> categorySlugs = new HashMap<>();
    private static HashMap<String, Integer> categoryIds = new HashMap<>();

    public static synchronized void init() {
        if (!categoryIds.isEmpty()) return;
        JsonObject response = NEXApplication.getInstance().getFastGson().fromJson(CurseForgeIntegration.accessAPI("https://api.curseforge.com/v1/categories?gameId=432"), JsonObject.class);
        if (response == null) return;
        JsonArray data = response.getAsJsonArray("data");
        for (JsonElement jsonElement : data) {
            JsonObject category = jsonElement.getAsJsonObject();
            categorySlugs.put(category.get("id").getAsInt(), category.get("slug").getAsString());
        }
        for (Map.Entry<Integer, String> entry : categorySlugs.entrySet()) {
            int key = entry.getKey();
            String value = entry.getValue();
            categoryIds.put(value, key);
        }
    }

    @Deprecated
    public static int getCategoryIdBySlug(String slug) {
        init();
        return categoryIds.getOrDefault(slug, -1);
    }

    public static String getCategorySlugById(int id) {
        init();
        return categorySlugs.get(id);
    }
}