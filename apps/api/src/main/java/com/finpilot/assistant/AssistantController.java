package com.finpilot.assistant;

import com.finpilot.assistant.AssistantDtos.AssistantRequest;
import com.finpilot.assistant.AssistantDtos.AssistantResponse;
import com.finpilot.assistant.AssistantDtos.CopilotRequest;
import com.finpilot.assistant.AssistantDtos.CopilotResponse;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.http.ResponseEntity;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/assistant")
public class AssistantController {
    private final AssistantService service;
    public AssistantController(AssistantService service) { this.service = service; }

    @PostMapping
    public AssistantResponse ask(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody AssistantRequest request) {
        return service.ask(UUID.fromString(jwt.getSubject()), request.message().trim(), request.conversationId());
    }

    @PostMapping("/copilot")
    public CopilotResponse copilot(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody CopilotRequest request) {
        return service.copilot(UUID.fromString(jwt.getSubject()), request);
    }

    @DeleteMapping("/{conversationId}")
    public ResponseEntity<Void> clear(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID conversationId) {
        service.clear(UUID.fromString(jwt.getSubject()), conversationId);
        return ResponseEntity.noContent().build();
    }
}
