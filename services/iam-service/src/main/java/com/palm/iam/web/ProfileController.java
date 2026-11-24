package com.palm.iam.web;

import com.palm.iam.service.ProfileService;
import com.palm.iam.web.dto.ProfilePatchRequest;
import com.palm.iam.web.dto.ProfileResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Profiles", description = "Client profile details: contacts, address, tax and suitability data, alert preferences")
@RestController
@RequestMapping("/api/iam/parties/{id}/profile")
@RequiredArgsConstructor
public class ProfileController {

    private final ProfileService profileService;

    @GetMapping
    public ProfileResponse get(@PathVariable Long id) {
        return profileService.get(id);
    }

    @Operation(summary = "Partial update; a change of email, phone, address or notification preferences publishes ProfileChanged")
    @PatchMapping
    public ProfileResponse patch(@PathVariable Long id, @Valid @RequestBody ProfilePatchRequest request) {
        return profileService.patch(id, request);
    }
}
