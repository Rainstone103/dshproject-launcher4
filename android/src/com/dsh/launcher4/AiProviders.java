package com.dsh.launcher4;

import java.util.Locale;

/** Built-in provider presets. Most providers expose an OpenAI-compatible API. */
public final class AiProviders {
    private AiProviders() {}

    public static final class Preset {
        public final String id;
        public final String name;
        public final String baseUrl;
        public final String protocol;
        Preset(String id, String name, String baseUrl, String protocol) {
            this.id = id;
            this.name = name;
            this.baseUrl = baseUrl;
            this.protocol = protocol;
        }
    }

    public static final String PROTO_OPENAI = "openai";
    public static final String PROTO_ANTHROPIC = "anthropic";
    public static final String PROTO_GEMINI = "gemini";

    public static final Preset[] PRESETS = {
            new Preset("openai", "OpenAI", "https://api.openai.com/v1", PROTO_OPENAI),
            new Preset("anthropic", "Anthropic Claude", "https://api.anthropic.com/v1", PROTO_ANTHROPIC),
            new Preset("gemini", "Google Gemini", "https://generativelanguage.googleapis.com/v1beta", PROTO_GEMINI),
            new Preset("deepseek", "DeepSeek", "https://api.deepseek.com/v1", PROTO_OPENAI),
            new Preset("qwen", "阿里云百炼 / Qwen", "https://dashscope.aliyuncs.com/compatible-mode/v1", PROTO_OPENAI),
            new Preset("zhipu", "智谱 GLM / CogView", "https://open.bigmodel.cn/api/paas/v4", PROTO_OPENAI),
            new Preset("moonshot", "Moonshot Kimi", "https://api.moonshot.cn/v1", PROTO_OPENAI),
            new Preset("doubao", "火山方舟 / 豆包", "https://ark.cn-beijing.volces.com/api/v3", PROTO_OPENAI),
            new Preset("siliconflow", "硅基流动 SiliconFlow", "https://api.siliconflow.cn/v1", PROTO_OPENAI),
            new Preset("openrouter", "OpenRouter", "https://openrouter.ai/api/v1", PROTO_OPENAI),
            new Preset("xai", "xAI Grok", "https://api.x.ai/v1", PROTO_OPENAI),
            new Preset("groq", "Groq", "https://api.groq.com/openai/v1", PROTO_OPENAI),
            new Preset("mistral", "Mistral", "https://api.mistral.ai/v1", PROTO_OPENAI),
            new Preset("custom", "自定义 / 自接 API", "", PROTO_OPENAI)
    };

    public static final String[] PROTOCOL_LABELS = {
            "OpenAI 兼容（/chat/completions 等）",
            "Anthropic（/messages）",
            "Google Gemini（generateContent）"
    };
    public static final String[] PROTOCOLS = { PROTO_OPENAI, PROTO_ANTHROPIC, PROTO_GEMINI };

    public static Preset find(String id) {
        if (id != null) {
            for (Preset p : PRESETS) if (p.id.equals(id)) return p;
        }
        return PRESETS[0];
    }

    public static Preset byIndex(int index) {
        if (index < 0 || index >= PRESETS.length) return PRESETS[0];
        return PRESETS[index];
    }

    public static int indexOf(String id) {
        for (int i = 0; i < PRESETS.length; i++) if (PRESETS[i].id.equals(id)) return i;
        return 0;
    }

    public static String protocolLabel(String protocol) {
        if (PROTO_ANTHROPIC.equals(protocol)) return PROTOCOL_LABELS[1];
        if (PROTO_GEMINI.equals(protocol)) return PROTOCOL_LABELS[2];
        return PROTOCOL_LABELS[0];
    }

    public static String protocolIdAt(int index) {
        if (index < 0 || index >= PROTOCOLS.length) return PROTO_OPENAI;
        return PROTOCOLS[index];
    }

    public static int protocolIndex(String id) {
        for (int i = 0; i < PROTOCOLS.length; i++) if (PROTOCOLS[i].equals(id)) return i;
        return 0;
    }

    public static String lower(String value) {
        return value == null ? "" : value.toLowerCase(Locale.ROOT);
    }
}
