package com.inventiq.repository;

import com.inventiq.entity.User;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UserRepository extends JpaRepository<User, String> {
    Optional<User> findByEmailIgnoreCase(String email);
    Optional<User> findByFirebaseUid(String firebaseUid);
    Optional<User> findByResetTokenHash(String resetTokenHash);
    boolean existsByEmailIgnoreCase(String email);
}
