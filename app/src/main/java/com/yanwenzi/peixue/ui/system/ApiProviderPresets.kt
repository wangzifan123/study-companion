package com.yanwenzi.peixue.ui.system

/**
 * 常见的 OpenAI 兼容接口预设：点一下就填好 Base URL，剩下只需要粘贴 API Key。
 * [sampleModel] 只是占位，真正可选的模型以「获取模型」拉到的列表为准。
 */
data class ApiProviderPreset(
    val id: String,
    val name: String,
    val baseUrl: String,
    val sampleModel: String? = null,
    val keyHint: String = "在供应商控制台创建 API Key",
    val requiresKey: Boolean = true,
)

val API_PROVIDER_PRESETS: List<ApiProviderPreset> = listOf(
    ApiProviderPreset(
        id = "deepseek",
        name = "DeepSeek",
        baseUrl = "https://api.deepseek.com/v1",
        sampleModel = "deepseek-chat",
    ),
    ApiProviderPreset(
        id = "siliconflow",
        name = "硅基流动",
        baseUrl = "https://api.siliconflow.cn/v1",
        sampleModel = "Qwen/Qwen2.5-7B-Instruct",
    ),
    ApiProviderPreset(
        id = "dashscope",
        name = "通义千问",
        baseUrl = "https://dashscope.aliyuncs.com/compatible-mode/v1",
        sampleModel = "qwen-plus",
    ),
    ApiProviderPreset(
        id = "moonshot",
        name = "Moonshot Kimi",
        baseUrl = "https://api.moonshot.cn/v1",
        sampleModel = "moonshot-v1-8k",
    ),
    ApiProviderPreset(
        id = "zhipu",
        name = "智谱 GLM",
        baseUrl = "https://open.bigmodel.cn/api/paas/v4",
        sampleModel = "glm-4-flash",
    ),
    ApiProviderPreset(
        id = "openai",
        name = "OpenAI",
        baseUrl = "https://api.openai.com/v1",
        sampleModel = "gpt-4o-mini",
    ),
    ApiProviderPreset(
        id = "openrouter",
        name = "OpenRouter",
        baseUrl = "https://openrouter.ai/api/v1",
    ),
    ApiProviderPreset(
        id = "ollama",
        name = "本机 Ollama",
        baseUrl = "http://10.0.2.2:11434/v1",
        keyHint = "本机服务通常不需要 Key，可留空",
        requiresKey = false,
    ),
)

fun presetById(id: String?): ApiProviderPreset? = API_PROVIDER_PRESETS.firstOrNull { it.id == id }
