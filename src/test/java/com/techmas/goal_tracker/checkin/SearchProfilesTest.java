package com.techmas.goal_tracker.checkin;

import org.junit.jupiter.api.Test;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.google.genai.text.GoogleGenAiTextEmbeddingModel;
import org.springframework.ai.model.google.genai.autoconfigure.embedding.GoogleGenAiTextEmbeddingAutoConfiguration;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.assertj.core.api.Assertions.assertThat;

class SearchProfilesTest {
    @Test
    void vectorStoreRequiresBothProfilesInEitherOrder() {
        for (String profiles : new String[]{"default", "ai", "supabase", "supabase,ai", "ai,supabase"}) {
            boolean enabled = profiles.contains("supabase") && profiles.contains("ai");
            new ApplicationContextRunner()
                    .withUserConfiguration(SearchEmbeddingConfiguration.class)
                    .withConfiguration(AutoConfigurations.of(GoogleGenAiTextEmbeddingAutoConfiguration.class))
                    .withInitializer(new ConfigDataApplicationContextInitializer())
                    .withPropertyValues("spring.profiles.active=" + profiles,
                            "GEMINI_API_KEY=dummy-test-key",
                            "spring.config.import=optional:classpath:unused-search-test.properties")
                    .run(context -> {
                        assertThat(context).hasNotFailed();
                        var environment = context.getEnvironment();
                        assertEquals(enabled ? "pgvector" : "none",
                                environment.getProperty("spring.ai.vectorstore.type"), profiles);
                        assertEquals(enabled ? "google-genai" : "none",
                                environment.getProperty("spring.ai.model.embedding.text"), profiles);
                        if (enabled) {
                            assertThat(context).hasSingleBean(EmbeddingModel.class);
                            GoogleGenAiTextEmbeddingModel model = context.getBean(GoogleGenAiTextEmbeddingModel.class);
                            assertEquals("gemini-embedding-001", model.options.getModel());
                            assertEquals(768, model.options.getDimensions());
                            assertEquals("768", environment.getProperty("spring.ai.google.genai.embedding.text.dimensions"));
                            assertEquals("768", environment.getProperty("spring.ai.vectorstore.pgvector.dimensions"));
                            assertEquals("check_in_search", environment.getProperty("spring.ai.vectorstore.pgvector.schema-name"));
                        } else {
                            assertThat(context).doesNotHaveBean(EmbeddingModel.class);
                        }
                    });
        }
    }
}
