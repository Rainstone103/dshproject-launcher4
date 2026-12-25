package com.dsh.launcher4;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/** Per-capability AI endpoint settings. Keys are stored in the app's private external files dir. */
public class AiConfig {
    public static final String KIND_LLM = "llm";
    public static final String KIND_IMAGE = "image";
    public static final String KIND_TTS = "tts";

    public static class Endpoint {
        public String provider = "openai";
        public String baseUrl = "https://api.openai.com/v1";
        public String protocol = "openai";
        public String apiKey = "";
        public String model = "";
        public String modelList = "[]";

        public JSONObject toJson() {
            JSONObject o = new JSONObject();
            try {
                o.put("provider", provider == null ? "openai" : provider);
                o.put("baseUrl", baseUrl == null ? "" : baseUrl);
                o.put("protocol", protocol == null ? "openai" : protocol);
                o.put("apiKey", apiKey == null ? "" : apiKey);
                o.put("model", model == null ? "" : model);
                o.put("modelList", modelList == null ? "[]" : modelList);
            } catch (Throwable ignored) {}
            return o;
        }

        public static Endpoint fromJson(JSONObject o) {
            Endpoint e = new Endpoint();
            if (o == null) return e;
            e.provider = o.optString("provider", "openai");
            e.baseUrl = o.optString("baseUrl", e.baseUrl);
            e.protocol = o.optString("protocol", "openai");
            e.apiKey = o.optString("apiKey", "");
            e.model = o.optString("model", "");
            e.modelList = o.optString("modelList", "[]");
            return e;
        }

        public List<String> modelList() {
            List<String> result = new ArrayList<>();
            try {
                JSONArray arr = new JSONArray(modelList == null ? "[]" : modelList);
                for (int i = 0; i < arr.length(); i++) {
                    String m = arr.optString(i, "");
                    if (!m.isEmpty() && !result.contains(m)) result.add(m);
                }
            } catch (Throwable ignored) {}
            return result;
        }

        public void setModelList(List<String> models) {
            JSONArray arr = new JSONArray();
            if (models != null) {
                for (String m : models) {
                    if (m != null && !m.isEmpty()) arr.put(m);
                }
            }
            modelList = arr.toString();
        }
    }

    public Endpoint llm = new Endpoint();
    public Endpoint image = new Endpoint();
    public Endpoint tts = new Endpoint();

    public Endpoint endpoint(String kind) {
        if (KIND_IMAGE.equals(kind)) return image;
        if (KIND_TTS.equals(kind)) return tts;
        return llm;
    }

    public static File file(Context context) {
        return new File(DataStore.root(context), "ai.json");
    }

    public static AiConfig load(Context context) {
        AiConfig config = new AiConfig();
        String text = DataStore.readText(file(context));
        if (text == null || text.trim().isEmpty()) return config;
        try {
            JSONObject o = new JSONObject(text);
            config.llm = Endpoint.fromJson(o.optJSONObject("llm"));
            config.image = Endpoint.fromJson(o.optJSONObject("image"));
            config.tts = Endpoint.fromJson(o.optJSONObject("tts"));
        } catch (Throwable ignored) {}
        return config;
    }

    public void save(Context context) {
        JSONObject o = new JSONObject();
        try {
            o.put("llm", llm.toJson());
            o.put("image", image.toJson());
            o.put("tts", tts.toJson());
        } catch (Throwable ignored) {}
        DataStore.writeText(file(context), o.toString());
    }
}
