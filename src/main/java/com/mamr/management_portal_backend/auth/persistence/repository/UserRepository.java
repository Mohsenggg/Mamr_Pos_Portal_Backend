package com.mamr.management_portal_backend.auth.persistence.repository;

import com.mamr.management_portal_backend.auth.persistence.model.User;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface UserRepository extends JpaRepository<User, UUID> {

    Optional<User> findByUsername(String username);
}
