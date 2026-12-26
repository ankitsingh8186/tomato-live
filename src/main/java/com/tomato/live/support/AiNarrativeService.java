package com.tomato.live.support;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.tomato.live.order.OrderStatus;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.util.Optional;

/** Optional LLM phrasing layer. All factual data is fetched by OrderSupportTools before this class is called. */
@Service
public class AiNarrativeService {
    private final String apiKey;
    private final String model;
    private final ObjectMapper mapper;
    private final RestClient client;

    public AiNarrativeService(@Value("${OPENAI_API_KEY:}") String apiKey,
                              @Value("${OPENAI_MODEL:gpt-4.1-mini}") String model,
                              ObjectMapper mapper) {
        this.apiKey = apiKey;
        this.model = model;
        this.mapper = mapper;
        this.client = RestClient.builder().baseUrl("https://api.openai.com/v1").build();
    }

    public Optional<String> phrase(String question, SupportResponse verifiedFacts) {
        if (apiKey == null || apiKey.isBlank()) return Optional.empty();
        try {
            ObjectNode request = mapper.createObjectNode();
            request.put("model", model);
            ArrayNode messages = request.putArray("messages");
            ObjectNode system = messages.addObject();
            system.put("role", "system");
            system.put("content", "You are a concise food-delivery support assistant. Use only the verified tool output in the next message. " +
                    "Never invent or change an order status, rider location, ETA, payment result, or delay reason. " +
                    "Do not add facts that are absent. If information is unavailable, say it is unavailable. " +
                    "Include the exact ORDER_STATUS token from the tool output in your response.");
            ObjectNode user = messages.addObject();
            user.put("role", "user");
            user.put("content", "Customer question: " + question + "\nVerified tool output: " + mapper.writeValueAsString(verifiedFacts)
                    + "\nThe exact status token is ORDER_STATUS=" + verifiedFacts.orderStatus().name());
            JsonNode response = client.post().uri("/chat/completions")
                    .header("Authorization", "Bearer " + apiKey)
                    .body(request).retrieve().body(JsonNode.class);
            String content = response == null ? null : response.path("choices").path(0).path("message").path("content").asText(null);
            if (content == null || content.isBlank()) return Optional.empty();
            // Guardrail: reject text that omits the authoritative status or names a different status.
            if (!content.contains("ORDER_STATUS=" + verifiedFacts.orderStatus().name())) return Optional.empty();
            for (OrderStatus status : OrderStatus.values()) {
                if (status != verifiedFacts.orderStatus() && content.matches("(?is).*\\b" + status.name() + "\\b.*")) return Optional.empty();
            }
            String customerText = content.replace("ORDER_STATUS=" + verifiedFacts.orderStatus().name(), "").trim();
            return customerText.isBlank() ? Optional.empty() : Optional.of(customerText);
        } catch (Exception ignored) {
            // Support stays available if the optional LLM service is unavailable.
            return Optional.empty();
        }
    }
}
