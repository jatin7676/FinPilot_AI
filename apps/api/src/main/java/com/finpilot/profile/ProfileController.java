package com.finpilot.profile;

import java.util.UUID;

import com.finpilot.profile.ProfileDtos.ProfileRequest;
import com.finpilot.profile.ProfileDtos.ProfileResponse;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/profile")
public class ProfileController {
    private final ProfileService profileService;
    public ProfileController(ProfileService profileService) { this.profileService = profileService; }
    @GetMapping
    public ProfileResponse get(@AuthenticationPrincipal Jwt jwt) { return profileService.get(userId(jwt)); }
    @PutMapping
    public ProfileResponse save(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody ProfileRequest request) {
        return profileService.save(userId(jwt), request);
    }
    private UUID userId(Jwt jwt) { return UUID.fromString(jwt.getSubject()); }
}
