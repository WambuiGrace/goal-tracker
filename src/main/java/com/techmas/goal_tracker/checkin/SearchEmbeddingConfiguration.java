package com.techmas.goal_tracker.checkin;

import org.springframework.ai.model.google.genai.autoconfigure.embedding.GoogleGenAiEmbeddingConnectionAutoConfiguration;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Profile;

// Spring AI's embedding connection initializes eagerly even with the model disabled.
// Import it explicitly here so ordinary H2/Supabase startup needs no AI credentials.
@Configuration(proxyBeanMethods = false)
@Profile("supabase & ai")
@Import(GoogleGenAiEmbeddingConnectionAutoConfiguration.class)
public class SearchEmbeddingConfiguration {}
