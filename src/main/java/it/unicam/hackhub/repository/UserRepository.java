package it.unicam.hackhub.repository;

import it.unicam.hackhub.model.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface UserRepository extends JpaRepository<User, Long> {

    /** Usernames are stored normalized (trimmed, lower case); pass a normalized value. */
    @Query("SELECT u FROM User u WHERE u.username.value = :username")
    Optional<User> findByUsername(@Param("username") String normalizedUsername);

    boolean existsByEmailIgnoreCase(String email);
}
