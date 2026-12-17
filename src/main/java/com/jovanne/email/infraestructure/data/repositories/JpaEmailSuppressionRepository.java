package com.jovanne.email.infraestructure.data.repositories;

import com.jovanne.email.domain.entities.EmailSuppression;
import com.jovanne.email.domain.interfaces.IEmailSuppressionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
@RequiredArgsConstructor
public class JpaEmailSuppressionRepository implements IEmailSuppressionRepository {

    private final IEmailSuppressionJpaRepository repository;

    @Override
    public boolean existsByEmail(String normalizedEmail) {
        return repository.existsByEmail(normalizedEmail);
    }

    @Override
    public Optional<EmailSuppression> findById(UUID id) {
        return repository.findById(id);
    }

    @Override
    public Page<EmailSuppression> findAll(String emailFilter, Pageable pageable) {
        if (emailFilter != null && !emailFilter.isBlank()) {
            return repository.findByEmailContainingIgnoreCase(emailFilter.trim(), pageable);
        }
        return repository.findAll(pageable);
    }

    @Override
    public EmailSuppression save(EmailSuppression suppression) {
        return repository.save(suppression);
    }

    @Override
    public void deleteById(UUID id) {
        repository.deleteById(id);
    }
}
