package com.dsh.launcher4;

import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Minimal HTTP client for LLM, image and speech APIs. All methods are blocking. */
public final class AiClient {
    private static final int TIMEOUT = 90000;
    private AiClient() {}

    public static List<String> fetchModels(AiConfig.Endpoint ep) throws Exception {
        if (ep == null) throw new Exception("没有 API 配置");
        String key = clean(ep.apiKey);
        if (key.isEmpty()) throw new Exception("请先填写 API Key");
        String base = baseUrl(ep);
        String protocol = protocol(ep);
        if (AiProviders.PROTO_ANTHROPIC.equals(protocol)) {
            Map<String, String> headers = new LinkedHashMap<>();
            headers.put("x-api-key", key);
            headers.put("anthropic-version", "2023-06-01");
            String text = requestText(base + "/models", "GET", headers, null);
            return parseModelList(new JSONObject(text));
        }
        if (AiProviders.PROTO_GEMINI.equals(protocol)) {
            Map<String, String> headers = new LinkedHashMap<>();
            headers.put("x-goog-api-key", key);
            String text = requestText(base + "/models", "GET", headers, null);
            return parseModelList(new JSONObject(text));
        }
        Map<String, String> headers = new LinkedHashMap<>();
        headers.put("Authorization", "Bearer " + key);
        String text = requestText(base + "/models", "GET", headers, null);
        return parseModelList(new JSONObject(text));
    }

    public static String chat(AiConfig.Endpoint ep, String system, String prompt) throws Exception {
        if (ep == null) throw new Exception("没有 API 配置");
        String key = clean(ep.apiKey);
        String model = clean(ep.model);
        if (key.isEmpty()) throw new Exception("请先填写 API Key");
        if (model.isEmpty()) throw new Exception("请先选择或填写模型");
        if (prompt == null) prompt = "";
        String protocol = protocol(ep);
        String base = baseUrl(ep);
        if (AiProviders.PROTO_ANTHROPIC.equals(protocol)) {
            JSONArray messages = new JSONArray();
            JSONObject user = new JSONObject();
            user.put("role", "user");
            user.put("content", prompt);
            messages.put(user);
            JSONObject body = new JSONObject();
            body.put("model", model);
            body.put("max_tokens", 4096);
            body.put("messages", messages);
            if (system != null && !system.isEmpty()) body.put("system", system);
            Map<String, String> headers = new LinkedHashMap<>();
            headers.put("x-api-key", key);
            headers.put("anthropic-version", "2023-06-01");
            String text = requestText(base + "/messages", "POST", headers, body.toString());
            JSONObject o = new JSONObject(text);
            JSONArray content = o.optJSONArray("content");
            StringBuilder sb = new StringBuilder();
            if (content != null) {
                for (int i = 0; i < content.length(); i++) {
                    JSONObject part = content.optJSONObject(i);
                    if (part != null) sb.append(part.optString("text", ""));
                }
            }
            String out = sb.toString().trim();
            if (out.isEmpty()) throw new Exception("模型返回了空内容");
            return out;
        }
        if (AiProviders.PROTO_GEMINI.equals(protocol)) {
            String full = (system == null || system.isEmpty())
                    ? prompt : system + "\n\n" + prompt;
            JSONObject part = new JSONObject();
            part.put("text", full);
            JSONArray parts = new JSONArray();
            parts.put(part);
            JSONObject content = new JSONObject();
            content.put("parts", parts);
            JSONArray contents = new JSONArray();
            contents.put(content);
            JSONObject body = new JSONObject();
            body.put("contents", contents);
            String m = model.startsWith("models/") ? model.substring(7) : model;
            Map<String, String> headers = new LinkedHashMap<>();
            headers.put("x-goog-api-key", key);
            String text = requestText(base + "/models/" + m + ":generateContent",
                    "POST", headers, body.toString());
            JSONObject o = new JSONObject(text);
            JSONArray candidates = o.optJSONArray("candidates");
            if (candidates != null && candidates.length() > 0) {
                JSONObject c = candidates.optJSONObject(0);
                JSONObject contentObj = c == null ? null : c.optJSONObject("content");
                JSONArray ps = contentObj == null ? null : contentObj.optJSONArray("parts");
                StringBuilder sb = new StringBuilder();
                if (ps != null) {
                    for (int i = 0; i < ps.length(); i++) {
                        JSONObject p = ps.optJSONObject(i);
                        if (p != null) sb.append(p.optString("text", ""));
                    }
                }
                String out = sb.toString().trim();
                if (!out.isEmpty()) return out;
            }
            throw new Exception("模型返回了空内容");
        }
        JSONArray messages = new JSONArray();
        if (system != null && !system.isEmpty()) {
            JSONObject sys = new JSONObject();
            sys.put("role", "system");
            sys.put("content", system);
            messages.put(sys);
        }
        JSONObject user = new JSONObject();
        user.put("role", "user");
        user.put("content", prompt);
        messages.put(user);
        JSONObject body = new JSONObject();
        body.put("model", model);
        body.put("messages", messages);
        body.put("temperature", 0.7);
        Map<String, String> headers = new LinkedHashMap<>();
        headers.put("Authorization", "Bearer " + key);
        String text = requestText(base + "/chat/completions", "POST", headers, body.toString());
        JSONObject o = new JSONObject(text);
        JSONArray choices = o.optJSONArray("choices");
        if (choices != null && choices.length() > 0) {
            JSONObject c = choices.optJSONObject(0);
            JSONObject msg = c == null ? null : c.optJSONObject("message");
            String out = msg == null ? "" : msg.optString("content", "");
            if (out != null && !out.trim().isEmpty()) return out.trim();
        }
        throw new Exception("模型返回了空内容");
    }

    public static byte[] generateImage(AiConfig.Endpoint ep, String prompt) throws Exception {
        return generateImage(ep, prompt, "1024x1024");
    }

    /**
     * Generates an image. If the provider rejects the requested size, falls back
     * to smaller alternatives (for icon packs: 64x64 -> 128x128 -> provider default).
     */
    public static byte[] generateImage(AiConfig.Endpoint ep, String prompt,
                                       String preferredSize) throws Exception {
        if (ep == null) throw new Exception("没有 API 配置");
        String key = clean(ep.apiKey);
        String model = clean(ep.model);
        if (key.isEmpty()) throw new Exception("请先填写生图 API Key");
        if (model.isEmpty()) throw new Exception("请先选择或填写生图模型");
        if (prompt == null || prompt.trim().isEmpty()) throw new Exception("缺少生图提示词");
        if (!AiProviders.PROTO_OPENAI.equals(protocol(ep))) {
            throw new Exception("生图目前仅支持 OpenAI 兼容图像接口；请选择 OpenAI 兼容厂商或自定义接口");
        }
        String base = baseUrl(ep);
        Map<String, String> headers = new LinkedHashMap<>();
        headers.put("Authorization", "Bearer " + key);
        List<String> sizes = new ArrayList<>();
        String preferred = preferredSize == null ? "" : preferredSize.trim();
        if (!preferred.isEmpty()) {
            sizes.add(preferred);
            if ("64x64".equalsIgnoreCase(preferred) || "64*64".equalsIgnoreCase(preferred)) {
                sizes.add("128x128");
            }
        }
        sizes.add("");
        Exception last = null;
        for (String size : sizes) {
            JSONObject body = new JSONObject();
            body.put("model", model);
            body.put("prompt", prompt);
            body.put("n", 1);
            if (!size.isEmpty()) body.put("size", size);
            body.put("response_format", "b64_json");
            try {
                String text;
                try {
                    text = requestText(base + "/images/generations", "POST", headers, body.toString());
                } catch (Exception first) {
                    if (isSizeRelated(first)) throw first;
                    // Some newer image models always return base64 and reject response_format.
                    body.remove("response_format");
                    text = requestText(base + "/images/generations", "POST", headers, body.toString());
                }
                return parseImageResponse(text, headers, key);
            } catch (Exception e) {
                last = e;
                if (!isSizeRelated(e)) throw e;
            }
        }
        throw last != null ? last : new Exception("生图接口没有返回图片");
    }

    private static byte[] parseImageResponse(String text, Map<String, String> headers,
                                             String key) throws Exception {
        JSONObject o = new JSONObject(text);
        JSONArray data = o.optJSONArray("data");
        if (data == null || data.length() == 0) throw new Exception("生图接口没有返回图片");
        JSONObject item = data.optJSONObject(0);
        if (item == null) throw new Exception("生图接口返回格式不对");
        String b64 = item.optString("b64_json", "");
        if (b64 != null && !b64.isEmpty()) {
            int comma = b64.indexOf(',');
            if (b64.startsWith("data:") && comma >= 0) b64 = b64.substring(comma + 1);
            return Base64.decode(b64, Base64.DEFAULT);
        }
        String url = item.optString("url", "");
        if (url != null && !url.isEmpty()) {
            try {
                return requestBytes(url, "GET", new LinkedHashMap<>(), null);
            } catch (Exception first) {
                Map<String, String> auth = new LinkedHashMap<>();
                auth.put("Authorization", "Bearer " + key);
                return requestBytes(url, "GET", auth, null);
            }
        }
        throw new Exception("生图接口没有返回 b64_json 或 url");
    }

    private static boolean isSizeRelated(Exception e) {
        if (e == null || e.getMessage() == null) return false;
        String m = e.getMessage().toLowerCase(java.util.Locale.ROOT);
        // Many OpenAI-compatible servers reject an unsupported size with a
        // generic 400/422 instead of naming the parameter. Fall back anyway.
        return m.contains("http 400") || m.contains("http 422")
                || m.contains("size") || m.contains("resolution") || m.contains("dimension")
                || m.contains("width") || m.contains("height")
                || m.contains("像素") || m.contains("尺寸") || m.contains("分辨率")
                || m.contains("大小");
    }

    public static byte[] speech(AiConfig.Endpoint ep, String text, String voice) throws Exception {
        if (ep == null) throw new Exception("没有 API 配置");
        String key = clean(ep.apiKey);
        String model = clean(ep.model);
        if (key.isEmpty()) throw new Exception("请先填写 TTS API Key");
        if (model.isEmpty()) throw new Exception("请先选择或填写 TTS 模型");
        if (text == null || text.trim().isEmpty()) throw new Exception("缺少要朗读的文字");
        if (!AiProviders.PROTO_OPENAI.equals(protocol(ep))) {
            throw new Exception("TTS 目前仅支持 OpenAI 兼容语音接口；请选择 OpenAI 兼容厂商或自定义接口");
        }
        JSONObject body = new JSONObject();
        body.put("model", model);
        body.put("input", text);
        body.put("voice", voice == null || voice.isEmpty() ? "alloy" : voice);
        body.put("response_format", "mp3");
        Map<String, String> headers = new LinkedHashMap<>();
        headers.put("Authorization", "Bearer " + key);
        return requestBytes(baseUrl(ep) + "/audio/speech", "POST", headers, body.toString());
    }

    private static List<String> parseModelList(JSONObject o) throws Exception {
        List<String> result = new ArrayList<>();
        JSONArray data = o.optJSONArray("data");
        if (data == null) data = o.optJSONArray("models");
        if (data != null) {
            for (int i = 0; i < data.length(); i++) {
                JSONObject item = data.optJSONObject(i);
                if (item == null) continue;
                String id = item.optString("id", item.optString("name", ""));
                if (id.startsWith("models/")) id = id.substring(7);
                if (!id.isEmpty() && !result.contains(id)) result.add(id);
            }
        }
        if (result.isEmpty()) throw new Exception("模型列表为空");
        Collections.sort(result, String.CASE_INSENSITIVE_ORDER);
        return result;
    }

    private static String requestText(String url, String method,
                                      Map<String, String> headers, String body) throws Exception {
        byte[] bytes = requestBytes(url, method, headers, body);
        return new String(bytes, StandardCharsets.UTF_8);
    }

    private static byte[] requestBytes(String url, String method,
                                       Map<String, String> headers, String body) throws Exception {
        HttpURLConnection conn = null;
        try {
            URL u = new URL(url);
            conn = (HttpURLConnection) u.openConnection();
            conn.setConnectTimeout(TIMEOUT);
            conn.setReadTimeout(TIMEOUT);
            conn.setRequestMethod(method);
            conn.setRequestProperty("Accept", "application/json");
            if (headers != null) {
                for (Map.Entry<String, String> e : headers.entrySet()) {
                    conn.setRequestProperty(e.getKey(), e.getValue());
                }
            }
            if (body != null) {
                conn.setDoOutput(true);
                conn.setRequestProperty("Content-Type", "application/json; charset=utf-8");
                byte[] data = body.getBytes(StandardCharsets.UTF_8);
                conn.setFixedLengthStreamingMode(data.length);
                try (OutputStream out = conn.getOutputStream()) {
                    out.write(data);
                    out.flush();
                }
            }
            int code = conn.getResponseCode();
            InputStream in = code >= 400 ? conn.getErrorStream() : conn.getInputStream();
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            if (in != null) {
                try (InputStream src = in) {
                    byte[] buf = new byte[16384];
                    int n;
                    while ((n = src.read(buf)) > 0) out.write(buf, 0, n);
                }
            }
            byte[] result = out.toByteArray();
            if (code >= 400) {
                String detail = new String(result, StandardCharsets.UTF_8);
                if (detail.length() > 600) detail = detail.substring(0, 600);
                throw new Exception("HTTP " + code + "：" + detail);
            }
            return result;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    private static String protocol(AiConfig.Endpoint ep) {
        return ep.protocol == null || ep.protocol.isEmpty()
                ? AiProviders.PROTO_OPENAI : ep.protocol;
    }

    private static String baseUrl(AiConfig.Endpoint ep) throws Exception {
        String b = ep.baseUrl == null ? "" : ep.baseUrl.trim();
        while (b.endsWith("/")) b = b.substring(0, b.length() - 1);
        if (b.isEmpty()) throw new Exception("请填写 API Base URL");
        if (!b.startsWith("http://") && !b.startsWith("https://")) {
            throw new Exception("API Base URL 需要以 http:// 或 https:// 开头");
        }
        return b;
    }

    private static String clean(String s) {
        return s == null ? "" : s.trim();
    }
}
