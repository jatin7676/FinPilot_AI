package com.finpilot.goals;

import java.net.URI;
import java.util.List;
import java.util.UUID;

import com.finpilot.goals.GoalDtos.GoalRequest;
import com.finpilot.goals.GoalDtos.GoalResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;
import org.springframework.http.ResponseEntity;

@RestController
@RequestMapping("/api/v1/goals")
public class GoalController {
    private final GoalService goalService;
    public GoalController(GoalService goalService) { this.goalService = goalService; }
    @GetMapping
    public List<GoalResponse> list(@AuthenticationPrincipal Jwt jwt) { return goalService.list(userId(jwt)); }
    @PostMapping
    public ResponseEntity<GoalResponse> create(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody GoalRequest request) {
        GoalResponse created = goalService.create(userId(jwt), request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}").buildAndExpand(created.id()).toUri();
        return ResponseEntity.created(location).body(created);
    }
    @PutMapping("/{id}")
    public GoalResponse update(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @Valid @RequestBody GoalRequest request) {
        return goalService.update(userId(jwt), id, request);
    }
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) { goalService.delete(userId(jwt), id); }
    private UUID userId(Jwt jwt) { return UUID.fromString(jwt.getSubject()); }
}
