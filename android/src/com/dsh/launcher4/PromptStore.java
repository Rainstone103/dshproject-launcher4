package com.dsh.launcher4;

import android.content.Context;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

/** Reads prompt templates from assets/prompts so they stay readable in the APK. */
public final class PromptStore {
    private PromptStore() {}

    /** Loads a prompt asset; lines whose trimmed value starts with # are text comments. */
    public static String load(Context context, String name) {
        if (context == null || name == null || name.isEmpty()) return "";
        try (InputStream in = context.getAssets().open("prompts/" + name + ".txt");
             BufferedReader reader = new BufferedReader(
                     new InputStreamReader(in, StandardCharsets.UTF_8))) {
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) {
                if (line.trim().startsWith("#")) continue;
                if (sb.length() > 0) sb.append('\n');
                sb.append(line);
            }
            return sb.toString().trim();
        } catch (Throwable e) {
            return "";
        }
    }

    /** Replaces {{KEY}} placeholders supplied as key, value pairs. */
    public static String fill(String template, String... pairs) {
        if (template == null) return "";
        String out = template;
        if (pairs != null) {
            for (int i = 0; i + 1 < pairs.length; i += 2) {
                String key = pairs[i];
                String value = pairs[i + 1];
                if (key == null) continue;
                out = out.replace("{{" + key + "}}", value == null ? "" : value);
            }
        }
        return out;
    }
}
