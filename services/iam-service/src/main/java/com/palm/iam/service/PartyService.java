package com.palm.iam.service;

import com.palm.iam.entity.PartyEntity;
import com.palm.iam.model.KycStatus;
import com.palm.iam.model.PartyType;
import com.palm.iam.repository.PartyRepository;
import com.palm.iam.web.dto.CreatePartyRequest;
import com.palm.iam.web.dto.PartyResponse;
import com.palm.iam.web.error.IamException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class PartyService {

    private final PartyRepository parties;
    private final IamMapper mapper;

    @Transactional(readOnly = true)
    public List<PartyResponse> list() {
        return parties.findAll(org.springframework.data.domain.Sort.by("id")).stream().map(mapper::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public PartyResponse get(Long id) {
        return mapper.toResponse(load(id));
    }

    @Transactional
    public PartyResponse create(CreatePartyRequest req) {
        if (req.partyType() == PartyType.ENTITY && req.dateOfBirth() != null) {
            throw IamException.badRequest("An ENTITY party has no date of birth");
        }
        if (req.partyType() == PartyType.PERSON && req.dateOfBirth() == null) {
            throw IamException.badRequest("dateOfBirth is required for a PERSON party");
        }
        PartyEntity p = new PartyEntity();
        p.setAlias(req.alias().trim());
        p.setPartyType(req.partyType());
        p.setDateOfBirth(req.dateOfBirth());
        p.setKycStatus(req.kycStatus() == null ? KycStatus.PENDING : req.kycStatus());
        return mapper.toResponse(parties.save(p));
    }

    @Transactional
    public PartyResponse changeKyc(Long id, KycStatus status) {
        PartyEntity p = load(id);
        p.setKycStatus(status);
        return mapper.toResponse(p);
    }

    PartyEntity load(Long id) {
        return parties.findById(id)
                .orElseThrow(() -> IamException.notFound("PARTY_NOT_FOUND", "Party " + id + " not found"));
    }
}
