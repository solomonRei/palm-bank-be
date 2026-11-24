package com.palm.iam.repository;

import com.palm.iam.entity.AccountEntity;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AccountRepository extends JpaRepository<AccountEntity, Long> {

    boolean existsByAccountNum(String accountNum);

    @org.springframework.data.jpa.repository.Query("select a.id from AccountEntity a where a.advisor = :advisor order by a.id")
    java.util.List<Long> idsAdvisedBy(@org.springframework.data.repository.query.Param("advisor") String advisor);

    @org.springframework.data.jpa.repository.Query(
            "select distinct o.account.id from AccountOwnerEntity o where o.party.id = :partyId order by o.account.id")
    java.util.List<Long> idsOwnedByParty(@org.springframework.data.repository.query.Param("partyId") Long partyId);

    @org.springframework.data.jpa.repository.Query(
            "select distinct o.party.id from AccountOwnerEntity o where o.account.advisor = :advisor")
    java.util.List<Long> partyIdsAdvisedBy(@org.springframework.data.repository.query.Param("advisor") String advisor);
}
