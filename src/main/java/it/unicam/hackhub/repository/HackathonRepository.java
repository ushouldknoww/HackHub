package it.unicam.hackhub.repository;

import it.unicam.hackhub.exception.NotFoundException;
import it.unicam.hackhub.model.Hackathon;
import it.unicam.hackhub.model.enums.HackathonStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface HackathonRepository extends JpaRepository<Hackathon, Long>, JpaSpecificationExecutor<Hackathon> {

    boolean existsByName(String name);

    /** Locks the hackathon row so that winner declaration and prize payout cannot run concurrently. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT h FROM Hackathon h WHERE h.id = :id")
    Optional<Hackathon> findByIdForUpdate(@Param("id") Long id);

    @Query("SELECT h.status FROM Hackathon h WHERE h.id = :id")
    Optional<HackathonStatus> findStatusById(@Param("id") Long id);

    @Query("SELECT COUNT(h) > 0 FROM Hackathon h WHERE h.id = :hackathonId AND h.organizer = :staffId")
    boolean existsOrganizer(@Param("hackathonId") Long hackathonId, @Param("staffId") Long staffId);

    @Query("SELECT COUNT(h) > 0 FROM Hackathon h WHERE h.id = :hackathonId AND :staffId MEMBER OF h.mentors")
    boolean existsMentor(@Param("hackathonId") Long hackathonId, @Param("staffId") Long staffId);

    @Query("SELECT COUNT(h) > 0 FROM Hackathon h WHERE h.id = :hackathonId AND h.judge = :staffId")
    boolean existsJudge(@Param("hackathonId") Long hackathonId, @Param("staffId") Long staffId);

    @Query("SELECT COUNT(h) > 0 FROM Hackathon h " +
           "WHERE h.id = :hackathonId AND (h.organizer = :staffId OR h.judge = :staffId OR :staffId MEMBER OF h.mentors)")
    boolean existsStaff(@Param("hackathonId") Long hackathonId, @Param("staffId") Long staffId);

    default Hackathon require(Long id) {
        return findById(id).orElseThrow(() -> new NotFoundException("Hackathon not found"));
    }

    default Hackathon requireForUpdate(Long id) {
        return findByIdForUpdate(id).orElseThrow(() -> new NotFoundException("Hackathon not found"));
    }

    default HackathonStatus requireStatus(Long id) {
        return findStatusById(id).orElseThrow(() -> new NotFoundException("Hackathon not found"));
    }
}
