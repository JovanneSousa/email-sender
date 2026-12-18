package com.jovanne.email.infraestructure.data.repositories;

import com.jovanne.email.domain.entities.EmailSuppression;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface IEmailSuppressionJpaRepository extends JpaRepository<EmailSuppression, UUID> {
    boolean existsByEmail(String email);

    Page<EmailSuppression> findByEmailContainingIgnoreCase(String email, Pageable pageable);
}
