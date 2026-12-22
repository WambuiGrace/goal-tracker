package com.techmas.goal_tracker.ai;

import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.google.genai.GoogleGenAiChatModel;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.env.Environment;
import org.springframework.test.context.ActiveProfiles;

import static org.junit.jupiter.api.Assertions.*;

// Builds the real provider client with dummy settings, without sending any request.
@SpringBootTest(properties = {
        "GEMINI_API_KEY=test-key-not-a-real-credential",
        "GEMINI_MODEL=test-model",
        "spring.config.import=optional:classpath:unused-ai-test.properties"
})
@ActiveProfiles("ai")
class AiProfileTest {
    @Autowired
    ChatModel model;

    @Autowired
    Environment environment;

    @Test
    void aiProfileCreatesGeminiModelWithConfiguredOptions() {
        assertInstanceOf(GoogleGenAiChatModel.class, model);
        assertEquals("test-model", model.getOptions().getModel());
        assertEquals(4096, model.getOptions().getMaxTokens());
        assertEquals("none", environment.getProperty("spring.ai.model.embedding.text"));
        assertEquals("none", environment.getProperty("spring.ai.vectorstore.type"));
    }
}
