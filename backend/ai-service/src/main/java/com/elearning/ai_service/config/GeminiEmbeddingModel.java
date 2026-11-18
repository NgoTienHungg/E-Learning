package com.elearning.ai_service.config;

import com.google.genai.Client;
import com.google.genai.types.ContentEmbedding;
import com.google.genai.types.EmbedContentConfig;
import com.google.genai.types.EmbedContentResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.AbstractEmbeddingModel;
import org.springframework.ai.embedding.Embedding;
import org.springframework.ai.embedding.EmbeddingRequest;
import org.springframework.ai.embedding.EmbeddingResponse;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

@Slf4j
public class GeminiEmbeddingModel extends AbstractEmbeddingModel {

    private final Client client;
    private final String modelName;

    public GeminiEmbeddingModel(String apiKey, String modelName) {
        if (StringUtils.hasText(apiKey)) {
            this.client = Client.builder().apiKey(apiKey).build();
        } else {
            this.client = null;
            log.warn("GEMINI_API_KEY is not configured for GeminiEmbeddingModel.");
        }
        this.modelName = StringUtils.hasText(modelName) ? modelName : "text-embedding-004";
    }

    @Override
    public int dimensions() {
        return 768;
    }

    @Override
    public float[] embed(Document document) {
        return embed(document.getText());
    }

    @Override
    public float[] embed(String text) {
        if (!StringUtils.hasText(text)) {
            return new float[768];
        }
        List<float[]> list = embed(List.of(text));
        return list.isEmpty() ? new float[768] : list.get(0);
    }

    @Override
    public List<float[]> embed(List<String> texts) {
        if (texts == null || texts.isEmpty() || client == null) {
            return Collections.emptyList();
        }
        List<float[]> results = new ArrayList<>();
        try {
            EmbedContentConfig config = EmbedContentConfig.builder().build();
            EmbedContentResponse response = client.models.embedContent(modelName, texts, config);
            Optional<List<ContentEmbedding>> embeddingsOpt = response.embeddings();
            if (embeddingsOpt.isPresent()) {
                for (ContentEmbedding ce : embeddingsOpt.get()) {
                    Optional<List<Float>> valsOpt = ce.values();
                    if (valsOpt.isPresent()) {
                        List<Float> vals = valsOpt.get();
                        float[] arr = new float[vals.size()];
                        for (int i = 0; i < vals.size(); i++) {
                            arr[i] = vals.get(i);
                        }
                        results.add(arr);
                    }
                }
            }
        } catch (Exception e) {
            log.error("Failed to generate embedding with Gemini model: {}: {}", modelName, e.getMessage(), e);
            throw new RuntimeException("Failed to generate embedding with Gemini model: " + modelName + " - " + e.getMessage(), e);
        }
        return results;
    }

    @Override
    public EmbeddingResponse call(EmbeddingRequest request) {
        List<String> instructions = request.getInstructions();
        List<float[]> vectors = embed(instructions);
        List<Embedding> embeddings = new ArrayList<>();
        for (int i = 0; i < vectors.size(); i++) {
            embeddings.add(new Embedding(vectors.get(i), i));
        }
        return new EmbeddingResponse(embeddings);
    }
}
