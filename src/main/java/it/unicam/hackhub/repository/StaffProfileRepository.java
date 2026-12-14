package it.unicam.hackhub.repository;

import it.unicam.hackhub.model.StaffProfile;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface StaffProfileRepository extends JpaRepository<StaffProfile, Long> {

    /** Expects an email already normalized by the {@code Email} value object (trimmed, lower case). */
    @Query("SELECT s FROM StaffProfile s WHERE s.email.value = :email")
    Optional<StaffProfile> findByEmail(@Param("email") String normalizedEmail);
}
