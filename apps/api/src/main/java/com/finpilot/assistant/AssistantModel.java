package com.finpilot.assistant;

interface AssistantModel {
    AssistantDtos.ModelAnswer complete(java.util.List<AssistantDtos.ChatTurn> history, String message,
            String researchContext, AssistantTools tools);

    AssistantDtos.CopilotModelAnswer completeCopilot(java.util.List<AssistantDtos.ChatTurn> history, String message,
            String pageContext, AssistantTools tools);
}
