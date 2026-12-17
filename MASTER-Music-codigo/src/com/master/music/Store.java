package com.master.music;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Favoritas, listas y ajustes, en SharedPreferences. */
public final class Store {
    private static Store instance;
    private final SharedPreferences prefs;
    private final Set<Long> favorites = new LinkedHashSet<Long>();
    public final Map<String, List<Long>> playlists = new LinkedHashMap<String, List<Long>>();

    public static synchronized Store get(Context c) {
        if (instance == null) instance = new Store(c.getApplicationContext());
        return instance;
    }

    private Store(Context c) {
        prefs = c.getSharedPreferences("master", Context.MODE_PRIVATE);
        favorites.addAll(ids(prefs.getString("favorites", "")));
        try {
            JSONArray all = new JSONArray(prefs.getString("playlists", "[]"));
            for (int i = 0; i < all.length(); i++) {
                JSONObject o = all.getJSONObject(i);
                playlists.put(o.getString("name"), ids(o.getString("ids")));
            }
        } catch (JSONException ignored) {}
    }

    public SharedPreferences prefs() { return prefs; }

    public static List<Long> ids(String s) {
        List<Long> out = new ArrayList<Long>();
        for (String p : s.split(",")) if (p.length() > 0) try { out.add(Long.parseLong(p)); } catch (NumberFormatException ignored) {}
        return out;
    }

    public static String join(Iterable<Long> ids) {
        StringBuilder b = new StringBuilder();
        for (Long id : ids) b.append(id).append(',');
        return b.toString();
    }

    public boolean isFavorite(long id) { return favorites.contains(id); }
    public List<Long> favorites() { return new ArrayList<Long>(favorites); }

    public boolean toggleFavorite(long id) {
        boolean added = !favorites.remove(id);
        if (added) favorites.add(id);
        prefs.edit().putString("favorites", join(favorites)).apply();
        return added;
    }

    public void savePlaylists() {
        JSONArray all = new JSONArray();
        try {
            for (Map.Entry<String, List<Long>> e : playlists.entrySet())
                all.put(new JSONObject().put("name", e.getKey()).put("ids", join(e.getValue())));
        } catch (JSONException ignored) {}
        prefs.edit().putString("playlists", all.toString()).apply();
    }
}
