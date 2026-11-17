package com.palm.persistence.repository;

import com.palm.persistence.model.AccountEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface AccountRepository extends JpaRepository<AccountEntity, Long> {

    @Query("select distinct a from AccountEntity a left join fetch a.positions p left join fetch p.asset where a.id = :id")
    Optional<AccountEntity> findWithPositionsById(@Param("id") Long id);

    @Query("select distinct a from AccountEntity a left join fetch a.positions p left join fetch p.asset order by a.id")
    List<AccountEntity> findAllWithPositions();

    boolean existsByAccountNum(String accountNum);
}
