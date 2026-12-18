package org.sopt.sopkathon.domain.gemini.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.google.genai.GoogleGenAiChatModel;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Slf4j
@Service
@Transactional(readOnly = true)
public class GeminiService {

    private final GoogleGenAiChatModel googleGenAiChatModel;
    private final String summaryPrompt;
    private final String refinePrompt;

    private static final Pattern PLACEHOLDER_PATTERN =
            Pattern.compile("\\{([a-zA-Z][a-zA-Z0-9_]*)}");

    public GeminiService(
            GoogleGenAiChatModel googleGenAiChatModel,
            @Value("${app.gemini.summary-prompt}") String summaryPrompt,
            @Value("${app.gemini.refine-prompt}") String refinePrompt
    ) {
        this.googleGenAiChatModel = googleGenAiChatModel;
        this.summaryPrompt = summaryPrompt;
        this.refinePrompt = refinePrompt;
    }

    public String ask(String records) {
        long start = System.nanoTime();
        log.info("Starting Gemini briefing generation");

        try {
            String prompt = buildPrompt(summaryPrompt, Map.of("records", records));
            String briefing = googleGenAiChatModel.call(prompt);

            log.info("Gemini briefing generation completed ({} ms)",
                    TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start));
            return briefing;
        } catch (RuntimeException exception) {
            log.warn("Gemini briefing generation failed ({} ms, {})",
                    TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start),
                    exception.getClass().getSimpleName());
            throw exception;
        }
    }

    public String refine(String contents, String instructions) {
        String prompt = buildPrompt(refinePrompt, Map.of(
                "contents", contents,
                "instructions", instructions
        ));

        return googleGenAiChatModel.call(prompt);
    }

    private String buildPrompt(String prompt, Map<String, String> variables) {

        return PLACEHOLDER_PATTERN.matcher(prompt)
                .replaceAll(match -> {
                    String key = match.group(1);
                    String value = variables.getOrDefault(key, match.group());

                    return Matcher.quoteReplacement(value);
                });
    }
}
