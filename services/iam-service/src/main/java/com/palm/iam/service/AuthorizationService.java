package com.palm.iam.service;

import com.palm.iam.entity.AuthorizationEntity;
import com.palm.iam.model.AuthorizationStatus;
import com.palm.iam.model.AuthorizationType;
import com.palm.iam.repository.AuthorizationRepository;
import com.palm.iam.web.dto.AuthorizationResponse;
import com.palm.iam.web.dto.CreateAuthorizationRequest;
import com.palm.iam.web.error.IamException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Locale;

/**
 * Transfer authorizations on file, with the ADA (Account Document Approval) review:
 * upload → ADA_PENDING → Home Office approves (ADA_APPROVED) or rejects (ADA_REJECTED, with a reason).
 * Only ADA_APPROVED documents are returned for {@code activeAt} queries and can be consumed. An LOA is single use: {@link #consume} moves it ACTIVE → USED and
 * remembers the transfer; {@link #release} is the compensation. SLOA and the IRA distribution form are
 * standing documents, so consume/release leave them unchanged. Both operations lock the row
 * (SELECT ... FOR UPDATE), so two concurrent consumes with different refs give one success and one 409.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AuthorizationService {

    private static final String NOT_AVAILABLE = "AUTHORIZATION_NOT_AVAILABLE";

    private final AuthorizationRepository authorizations;
    private final AccountService accountService;
    private final IamMapper mapper;
    private final AccessService access;
    private final Clock clock;

    @Transactional(readOnly = true)
    public List<AuthorizationResponse> list(Long accountId, Instant activeAt) {
        accountService.load(accountId);
        List<AuthorizationEntity> found = activeAt == null
                ? authorizations.findByAccountIdOrderById(accountId)
                : authorizations.findValidAt(accountId, AuthorizationStatus.ADA_APPROVED, activeAt);
        return found.stream().map(mapper::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public AuthorizationResponse get(Long authId) {
        return mapper.toResponse(load(authId));
    }

    @Transactional
    public AuthorizationResponse create(Long accountId, CreateAuthorizationRequest req) {
        accountService.load(accountId);
        boolean needsPayee = req.type() == AuthorizationType.LOA || req.type() == AuthorizationType.SLOA;
        if (needsPayee) {
            if (req.payeeAccountId() == null) {
                throw IamException.badRequest(req.type() + " requires payeeAccountId");
            }
            if (req.payeeAccountId().equals(accountId)) {
                throw IamException.badRequest("payeeAccountId must differ from the authorizing account");
            }
            accountService.load(req.payeeAccountId());
        } else if (req.payeeAccountId() != null) {
            throw IamException.badRequest(req.type() + " must not name a payee");
        }
        if (req.maxAmount() != null && req.maxAmount().compareTo(BigDecimal.ZERO) <= 0) {
            throw IamException.badRequest("maxAmount must be positive");
        }
        Instant now = clock.instant();
        Instant validFrom = req.validFrom() == null ? now : req.validFrom();
        if (req.validUntil() != null && !req.validUntil().isAfter(validFrom)) {
            throw IamException.badRequest("validUntil must be after validFrom");
        }
        AuthorizationEntity a = new AuthorizationEntity();
        a.setAccountId(accountId);
        a.setType(req.type());
        a.setPayeeAccountId(req.payeeAccountId());
        a.setAssetCode(req.assetCode() == null || req.assetCode().isBlank() ? null
                : req.assetCode().trim().toUpperCase(Locale.ROOT));
        a.setMaxAmount(req.maxAmount());
        a.setValidFrom(validFrom);
        a.setValidUntil(req.validUntil());
        a.setStatus(AuthorizationStatus.ADA_PENDING);
        java.util.Optional<AccessService.Actor> actor = access.current();
        java.util.Set<Long> visible = actor.map(x -> access.visibleAccounts(x.effective())).orElse(null);
        if (visible != null && !visible.contains(accountId)) {
            throw new IamException(org.springframework.http.HttpStatus.FORBIDDEN, "ACCOUNT_ACCESS_DENIED",
                    "User '" + actor.get().username() + "' has no access to account " + accountId);
        }
        a.setUploadedBy(actor.map(AccessService.Actor::username).orElse(null));
        a.setSignedByAllOwners(req.signedByAllOwners());
        a.setMedallionGuaranteed(req.medallionGuaranteed());
        a.setCreatedAt(now);
        AuthorizationEntity saved = authorizations.save(a);
        log.info("Uploaded {} {} for account {} (payee {}) by {}, waiting for ADA review", saved.getType(), saved.getId(),
                accountId, saved.getPayeeAccountId(), actor.map(AccessService.Actor::describe).orElse("system"));
        return mapper.toResponse(saved);
    }

    @Transactional
    public AuthorizationResponse consume(Long authId, String transferRef) {
        AuthorizationEntity a = lock(authId);
        if (a.getStatus() == AuthorizationStatus.REVOKED) {
            throw IamException.conflict(NOT_AVAILABLE, "Authorization " + authId + " is revoked");
        }
        if (a.getStatus() == AuthorizationStatus.USED) {
            if (transferRef.equals(a.getConsumedByTransferRef())) {
                return mapper.toResponse(a); // idempotent repeat
            }
            throw IamException.conflict(NOT_AVAILABLE,
                    "Authorization " + authId + " was already used by transfer " + a.getConsumedByTransferRef());
        }
        if (a.getStatus() != AuthorizationStatus.ADA_APPROVED) {
            throw IamException.conflict(NOT_AVAILABLE, "Authorization " + authId + " is " + a.getStatus()
                    + "; only ADA_APPROVED documents can be used");
        }
        if (!a.isValidAt(clock.instant())) {
            throw IamException.conflict(NOT_AVAILABLE, "Authorization " + authId + " is outside its validity period");
        }
        if (a.isSingleUse()) {
            a.setStatus(AuthorizationStatus.USED);
            a.setConsumedByTransferRef(transferRef);
            log.info("LOA {} consumed by transfer {}", authId, transferRef);
        }
        return mapper.toResponse(a);
    }

    @Transactional
    public AuthorizationResponse release(Long authId, String transferRef) {
        AuthorizationEntity a = lock(authId);
        if (a.getStatus() == AuthorizationStatus.REVOKED) {
            throw IamException.conflict(NOT_AVAILABLE, "Authorization " + authId + " is revoked");
        }
        if (a.getStatus() == AuthorizationStatus.USED) {
            if (!transferRef.equals(a.getConsumedByTransferRef())) {
                throw IamException.conflict(NOT_AVAILABLE,
                        "Authorization " + authId + " is used by another transfer " + a.getConsumedByTransferRef());
            }
            a.setStatus(AuthorizationStatus.ADA_APPROVED);
            a.setConsumedByTransferRef(null);
            log.info("LOA {} released by transfer {}", authId, transferRef);
        }
        return mapper.toResponse(a);
    }

    @Transactional
    public AuthorizationResponse revoke(Long authId) {
        AuthorizationEntity a = lock(authId);
        if (a.getStatus() == AuthorizationStatus.USED) {
            throw IamException.conflict(NOT_AVAILABLE, "Authorization " + authId + " is already used and cannot be revoked");
        }
        a.setStatus(AuthorizationStatus.REVOKED);
        return mapper.toResponse(a);
    }

    /** ADA approval by Home Office: the document starts counting for eligibility. */
    @Transactional
    public AuthorizationResponse approve(Long authId, String note, String reviewedBy) {
        return review(authId, true, note, reviewedBy);
    }

    /** ADA rejection by Home Office; a reason is required so the uploader knows what to fix. */
    @Transactional
    public AuthorizationResponse reject(Long authId, String note, String reviewedBy) {
        if (note == null || note.isBlank()) {
            throw IamException.badRequest("A rejection needs a note explaining what is wrong with the document");
        }
        return review(authId, false, note, reviewedBy);
    }

    private AuthorizationResponse review(Long authId, boolean approve, String note, String reviewedBy) {
        String reviewer = access.requireHo(reviewedBy).getUsername();
        AuthorizationEntity a = lock(authId);
        if (a.getStatus() != AuthorizationStatus.ADA_PENDING) {
            throw IamException.conflict("ADA_NOT_PENDING", "Authorization " + authId + " is " + a.getStatus()
                    + "; only ADA_PENDING documents can be reviewed");
        }
        if (reviewer.equals(a.getUploadedBy())) {
            throw IamException.conflict("ADA_FOUR_EYES", "User '" + reviewer + "' uploaded document " + authId
                    + " and cannot review it");
        }
        a.setStatus(approve ? AuthorizationStatus.ADA_APPROVED : AuthorizationStatus.ADA_REJECTED);
        a.setReviewedBy(reviewer);
        a.setReviewedAt(clock.instant());
        a.setReviewNote(note == null || note.isBlank() ? null : note.trim());
        log.info("ADA {} {} {} of account {} by {}", approve ? "approved" : "rejected", a.getType(), authId,
                a.getAccountId(), access.current().map(AccessService.Actor::describe).orElse(reviewer));
        return mapper.toResponse(a);
    }

    private AuthorizationEntity load(Long authId) {
        return authorizations.findById(authId).orElseThrow(() -> notFound(authId));
    }

    private AuthorizationEntity lock(Long authId) {
        return authorizations.findForUpdate(authId).orElseThrow(() -> notFound(authId));
    }

    private static IamException notFound(Long authId) {
        return IamException.notFound("AUTHORIZATION_NOT_FOUND", "Authorization " + authId + " not found");
    }
}
