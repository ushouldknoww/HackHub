package it.unicam.hackhub.repository;

import it.unicam.hackhub.model.Invitation;
import it.unicam.hackhub.model.enums.InvitationStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface InvitationRepository extends JpaRepository<Invitation, Long> {

    @Query("SELECT COUNT(i) > 0 FROM Invitation i WHERE i.team = :teamId AND i.invitee = :inviteeId AND i.status = :status")
    boolean existsByTeamIdAndInviteeIdAndStatus(@Param("teamId") Long teamId,
                                                @Param("inviteeId") Long inviteeId,
                                                @Param("status") InvitationStatus status);

    @Query("SELECT i FROM Invitation i WHERE i.invitee = :inviteeId ORDER BY i.id DESC")
    List<Invitation> findByInviteeId(@Param("inviteeId") Long inviteeId);

    @Query("SELECT i FROM Invitation i WHERE i.id = :id AND i.invitee = :inviteeId")
    Optional<Invitation> findByIdAndInviteeId(@Param("id") Long id, @Param("inviteeId") Long inviteeId);
}
