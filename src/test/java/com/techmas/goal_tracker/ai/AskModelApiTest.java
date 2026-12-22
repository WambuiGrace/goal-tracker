package com.techmas.goal_tracker.ai;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class AskModelApiTest {
    @Autowired
    MockMvc mvc;

    // A fake model keeps all tests offline, even the success path.
    @MockitoBean
    ChatModel chatModel;

    @BeforeEach
    void modelDefaults() {
        when(chatModel.getOptions()).thenReturn(ChatOptions.builder().build());
    }

    @Test
    void returnsTheQuestionAndModelAnswer() throws Exception {
        when(chatModel.call(any(Prompt.class))).thenAnswer(invocation -> {
            Prompt prompt = invocation.getArgument(0);
            assertEquals("Give me one tip", prompt.getUserMessage().getText());
            return response("Start with one small step.");
        });
        mvc.perform(get("/api/ai/ask").param("q", "Give me one tip"))
                .andDo(result -> {
                    if (result.getResolvedException() != null) {
                        throw new AssertionError("Unexpected model failure", result.getResolvedException());
                    }
                })
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.question").value("Give me one tip"))
                .andExpect(jsonPath("$.answer").value("Start with one small step."));
        verify(chatModel).call(any(Prompt.class));
    }

    @Test
    void providerFailureDoesNotExposeInternalDetails() throws Exception {
        when(chatModel.call(any(Prompt.class))).thenThrow(new IllegalStateException("sensitive provider detail"));
        expectBadGateway();
    }

    @Test
    void blankAnswerIsBadGateway() throws Exception {
        when(chatModel.call(any(Prompt.class))).thenReturn(response("  "));
        expectBadGateway();
    }

    @Test
    void noGenerationsIsBadGateway() throws Exception {
        when(chatModel.call(any(Prompt.class))).thenReturn(new ChatResponse(List.of()));
        expectBadGateway();
    }

    @Test
    void invalidQuestionDoesNotCallTheModel() throws Exception {
        mvc.perform(get("/api/ai/ask").param("q", " ")).andExpect(status().isBadRequest());
        verifyNoInteractions(chatModel);
    }

    private void expectBadGateway() throws Exception {
        mvc.perform(get("/api/ai/ask").param("q", "Give me one tip"))
                .andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.detail").value("AI could not return an answer; try again later"));
        verify(chatModel).call(any(Prompt.class));
    }

    private static ChatResponse response(String text) {
        return new ChatResponse(List.of(new Generation(new AssistantMessage(text))));
    }
}
