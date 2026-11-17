package com.palm.persistence.repository;

import com.palm.persistence.model.TemplateEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface TemplateRepository extends JpaRepository<TemplateEntity, Long> {
    List<TemplateEntity> findAllByOrderByIdAsc();
}
