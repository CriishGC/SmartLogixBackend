package com.smartlogix.auth.repository;

import com.smartlogix.auth.domain.UserEntity; // Importamos UserEntity
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface UserRepository extends JpaRepository<UserEntity, Long> { // Cambiamos User por UserEntity
    Optional<UserEntity> findByUsername(String username);
    Optional<UserEntity> findByEmail(String email);
}