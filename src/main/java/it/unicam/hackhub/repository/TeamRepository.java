package it.unicam.hackhub.repository;

import it.unicam.hackhub.model.Team;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface TeamRepository extends JpaRepository<Team, Long> {

    boolean existsByName(String name);

    @Query("SELECT COUNT(t) > 0 FROM Team t WHERE :userId MEMBER OF t.members")
    boolean existsByMemberId(@Param("userId") Long userId);

    @Query("SELECT t FROM Team t WHERE :userId MEMBER OF t.members")
    Optional<Team> findByMemberId(@Param("userId") Long userId);

    @Query("SELECT t FROM Team t WHERE t.leader = :userId")
    Optional<Team> findByLeaderId(@Param("userId") Long userId);
}
