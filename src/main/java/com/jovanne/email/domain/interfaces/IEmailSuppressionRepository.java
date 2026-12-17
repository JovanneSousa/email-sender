package com.jovanne.email.domain.interfaces;

import com.jovanne.email.domain.entities.EmailSuppression;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.Optional;
import java.util.UUID;

public interface IEmailSuppressionRepository {
    boolean existsByEmail(String normalizedEmail);

    Optional<EmailSuppression> findById(UUID id);

    Page<EmailSuppression> findAll(String emailFilter, Pageable pageable);

    EmailSuppression save(EmailSuppression suppression);

    void deleteById(UUID id);
}
