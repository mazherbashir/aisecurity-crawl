package com.raggen.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;

@Configuration
@ConfigurationProperties(prefix = "raggen.llm")
public class LlmClientConfig {

    private String geminiApiKey = "";
    private String defaultGeminiModel = "gemini-3.1-flash-lite";
    private String ollamaBaseUrl = "http://localhost:11434";
    private String defaultOllamaModel = "llama3.2";
    private double geminiInputCostPerMillionTokens = 0.10;
    private double geminiOutputCostPerMillionTokens = 0.40;

    @Bean(name = "ollamaRestClient")
    public RestClient ollamaRestClient() {
        return RestClient.builder()
                .baseUrl(ollamaBaseUrl)
                .build();
    }

    public String getGeminiApiKey() {
        if (geminiApiKey != null && !geminiApiKey.isBlank()) {
            return geminiApiKey;
        }
        String envKey = System.getenv("GOOGLE_API_KEY");
        return envKey != null ? envKey : "";
    }

    public void setGeminiApiKey(String geminiApiKey) {
        this.geminiApiKey = geminiApiKey;
    }

    public String getDefaultGeminiModel() {
        return defaultGeminiModel;
    }

    public void setDefaultGeminiModel(String defaultGeminiModel) {
        this.defaultGeminiModel = defaultGeminiModel;
    }

    public String getOllamaBaseUrl() {
        return ollamaBaseUrl;
    }

    public void setOllamaBaseUrl(String ollamaBaseUrl) {
        this.ollamaBaseUrl = ollamaBaseUrl;
    }

    public String getDefaultOllamaModel() {
        return defaultOllamaModel;
    }

    public void setDefaultOllamaModel(String defaultOllamaModel) {
        this.defaultOllamaModel = defaultOllamaModel;
    }

    public double getGeminiInputCostPerMillionTokens() {
        return geminiInputCostPerMillionTokens;
    }

    public void setGeminiInputCostPerMillionTokens(double geminiInputCostPerMillionTokens) {
        this.geminiInputCostPerMillionTokens = geminiInputCostPerMillionTokens;
    }

    public double getGeminiOutputCostPerMillionTokens() {
        return geminiOutputCostPerMillionTokens;
    }

    public void setGeminiOutputCostPerMillionTokens(double geminiOutputCostPerMillionTokens) {
        this.geminiOutputCostPerMillionTokens = geminiOutputCostPerMillionTokens;
    }
}
