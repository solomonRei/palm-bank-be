package com.palm.iam.web;

import com.palm.iam.service.AuthorizationService;
import com.palm.iam.web.dto.AuthorizationResponse;
import com.palm.iam.web.dto.CreateAuthorizationRequest;
import com.palm.iam.web.dto.TransferRefRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.List;

@Tag(name = "Authorizations", description = "LOA, SLOA and IRA distribution forms on file, with ADA review")
@RestController
@RequestMapping("/api/iam")
@RequiredArgsConstructor
public class AuthorizationController {

    private final AuthorizationService authorizationService;

    @Operation(summary = "Authorizations of an account; with activeAt only ACTIVE ones valid at that instant")
    @GetMapping("/accounts/{id}/authorizations")
    public List<AuthorizationResponse> list(@PathVariable Long id,
                                            @RequestParam(required = false)
                                            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant activeAt) {
        return authorizationService.list(id, activeAt);
    }

    @PostMapping("/accounts/{id}/authorizations")
    @ResponseStatus(HttpStatus.CREATED)
    public AuthorizationResponse create(@PathVariable Long id, @Valid @RequestBody CreateAuthorizationRequest request) {
        return authorizationService.create(id, request);
    }

    @GetMapping("/authorizations/{authId}")
    public AuthorizationResponse get(@PathVariable Long authId) {
        return authorizationService.get(authId);
    }

    @Operation(summary = "Use an authorization for a transfer (LOA becomes USED; idempotent per transferRef)")
    @PostMapping("/authorizations/{authId}/consume")
    public AuthorizationResponse consume(@PathVariable Long authId, @Valid @RequestBody TransferRefRequest request) {
        return authorizationService.consume(authId, request.transferRef());
    }

    @Operation(summary = "Compensation: return an LOA used by this transfer to ACTIVE")
    @PostMapping("/authorizations/{authId}/release")
    public AuthorizationResponse release(@PathVariable Long authId, @Valid @RequestBody TransferRefRequest request) {
        return authorizationService.release(authId, request.transferRef());
    }

    @Operation(summary = "ADA approval (Home Office): ADA_PENDING → ADA_APPROVED")
    @PostMapping("/authorizations/{authId}/ada/approve")
    public AuthorizationResponse adaApprove(@PathVariable Long authId,
                                            @Valid @RequestBody(required = false) com.palm.iam.web.dto.AdaReviewRequest request) {
        return authorizationService.approve(authId, request == null ? null : request.note(),
                request == null ? null : request.reviewedBy());
    }

    @Operation(summary = "ADA rejection (Home Office): ADA_PENDING → ADA_REJECTED, note required")
    @PostMapping("/authorizations/{authId}/ada/reject")
    public AuthorizationResponse adaReject(@PathVariable Long authId,
                                           @Valid @RequestBody com.palm.iam.web.dto.AdaReviewRequest request) {
        return authorizationService.reject(authId, request.note(), request.reviewedBy());
    }

    @DeleteMapping("/authorizations/{authId}")
    public AuthorizationResponse revoke(@PathVariable Long authId) {
        return authorizationService.revoke(authId);
    }
}
