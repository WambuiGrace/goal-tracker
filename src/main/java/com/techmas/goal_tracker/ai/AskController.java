package com.techmas.goal_tracker.ai;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
public class AskController {

    public record Answer(String question, String answer) {}

    private final ObjectProvider<ChatModel> chatModel;

    public AskController(ObjectProvider<ChatModel> chatModel) {
        this.chatModel = chatModel;
    }

    @GetMapping("/api/ai/ask")
    public Answer ask(@RequestParam("q") String q) {
        if (q.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "q can't be empty");
        }

        // Without the ai profile, the rest of the application still works.
        ChatModel model = chatModel.getIfAvailable();
        if (model == null) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "AI is switched off: run with the ai profile");
        }

        String answer;
        try {
            answer = ChatClient.create(model).prompt().user(q).call().content();
        } catch (RuntimeException exception) {
            // Provider errors may contain request details; keep them out of the API response.
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,
                    "AI could not return an answer; try again later", exception);
        }
        if (answer == null || answer.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,
                    "AI could not return an answer; try again later");
        }
        return new Answer(q, answer);
    }
}
