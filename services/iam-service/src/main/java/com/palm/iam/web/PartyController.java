package com.palm.iam.web;

import com.palm.iam.service.PartyService;
import com.palm.iam.web.dto.CreatePartyRequest;
import com.palm.iam.web.dto.KycRequest;
import com.palm.iam.web.dto.PartyResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@Tag(name = "Parties", description = "Clients (persons and entities) and their KYC status")
@RestController
@RequestMapping("/api/iam/parties")
@RequiredArgsConstructor
public class PartyController {

    private final PartyService partyService;

    @GetMapping
    public List<PartyResponse> list() {
        return partyService.list();
    }

    @GetMapping("/{id}")
    public PartyResponse get(@PathVariable Long id) {
        return partyService.get(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public PartyResponse create(@Valid @RequestBody CreatePartyRequest request) {
        return partyService.create(request);
    }

    @PutMapping("/{id}/kyc")
    public PartyResponse changeKyc(@PathVariable Long id, @Valid @RequestBody KycRequest request) {
        return partyService.changeKyc(id, request.kycStatus());
    }
}
