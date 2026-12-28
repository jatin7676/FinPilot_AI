package com.finpilot.assistant;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.UUID;
import com.finpilot.research.FundDtos.FundDetail;

public final class AssistantDtos {
    private AssistantDtos() {}

    public record AssistantRequest(@NotBlank @Size(max = 2000) String message, UUID conversationId) {}

    public record CopilotRequest(@NotBlank @Size(max = 1000) String message, UUID conversationId,
            @Size(max = 40) String pageContext, @Size(max = 600) String screenSnapshot) {}

    public record FollowUpQuestion(String question, List<String> options) {}

    public record AssistantResponse(UUID conversationId, String answer, List<String> assumptions, List<String> sources,
            List<String> warnings, String clarificationQuestion, List<FundDetail> researchExamples,
            List<FollowUpQuestion> followUpQuestions, RunMetadata run) {}

    public record CopilotResponse(UUID conversationId, String answer, List<String> sources,
            List<String> warnings, RunMetadata run) {}

    public record ChatTurn(String user, String assistant) {}

    public record RunMetadata(UUID runId, String model, List<String> toolsUsed, long durationMillis) {}

    public record ModelAnswer(String answer, List<String> assumptions, List<String> warnings,
            String clarificationQuestion, List<FollowUpQuestion> followUpQuestions) {}

    public record CopilotModelAnswer(String answer, List<String> warnings) {}
}
