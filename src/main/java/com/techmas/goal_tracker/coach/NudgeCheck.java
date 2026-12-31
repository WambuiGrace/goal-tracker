package com.techmas.goal_tracker.coach;

import org.springframework.ai.chat.metadata.FinishReasonCategory;

import java.util.LinkedHashSet;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

// Checks the model's answer in code, before anyone sees it.
// Pure logic: the answer, why the model stopped, and the facts it was given in → a problem, or none.
public final class NudgeCheck {

    private NudgeCheck() {}

    // 2–3 short sentences fit easily. Three paragraphs don't.
    static final int MAX_LENGTH = 400;

    // A whole number, like 4, 12 or 100.
    private static final Pattern NUMBER = Pattern.compile("\\d+");

    // Empty Optional = the answer passed. Otherwise, what's wrong with it.
    public static Optional<String> problem(String answer, String finishReason, String facts) {
        // Each provider has its own word for "finished on its own": Gemini says STOP, OCI COMPLETE,
        // OpenAI stop. Spring AI sorts them into categories; anything but COMPLETED
        // (MAX_TOKENS → TRUNCATED, SAFETY → FILTERED, unknown → OTHER) means it stopped early.
        if (FinishReasonCategory.categorize(finishReason) != FinishReasonCategory.COMPLETED) {
            return Optional.of("didn't finish: " + finishReason);
        }
        if (answer == null || answer.isBlank()) {
            return Optional.of("empty answer");
        }
        String text = answer.strip();
        if (text.length() > MAX_LENGTH) {
            return Optional.of("too long: " + text.length() + " characters");
        }
        // Every number in the answer must be one we sent. The rules ask for digits, so we don't look for "four".
        Set<String> sent = numbers(facts);
        for (String n : numbers(text)) {
            if (!sent.contains(n)) {
                return Optional.of("says " + n + ", which isn't in the facts");
            }
        }
        return Optional.empty();
    }

    // Every whole number in a text: "Read 12 books, 3 weeks ago" → [12, 3]
    private static Set<String> numbers(String text) {
        Set<String> found = new LinkedHashSet<>();
        Matcher m = NUMBER.matcher(text);
        while (m.find()) {
            found.add(m.group());
        }
        return found;
    }
}
