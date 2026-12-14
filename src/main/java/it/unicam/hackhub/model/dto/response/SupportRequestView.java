package it.unicam.hackhub.model.dto.response;

import it.unicam.hackhub.model.SupportRequest;
import it.unicam.hackhub.model.enums.SupportRequestStatus;
import it.unicam.hackhub.model.enums.Urgency;
import it.unicam.hackhub.model.valueobjs.SupportCallBooking;
import it.unicam.hackhub.model.valueobjs.SupportReply;

import java.time.Duration;
import java.time.LocalDateTime;

/** A support ticket; reply and call fields are null until a mentor answers or books a call. */
public record SupportRequestView(
        Long id,
        Long hackathonId,
        Long participatingTeamId,
        String teamName,
        String title,
        String description,
        Urgency urgency,
        SupportRequestStatus status,
        LocalDateTime createdAt,
        Long replyMentorId,
        String replyMessage,
        LocalDateTime repliedAt,
        Long callMentorId,
        LocalDateTime callStartsAt,
        Duration callDuration,
        String callMeetingURL
) {
    public static SupportRequestView from(SupportRequest request, String teamName) {
        SupportReply reply = request.getReply();
        SupportCallBooking call = request.getCallBooking();
        return new SupportRequestView(request.getId(), request.getHackathon(), request.getParticipatingTeam(),
                teamName, request.getTitle(), request.getDescription(), request.getUrgency(), request.getStatus(),
                request.getCreatedAt(),
                reply != null ? reply.getMentor() : null,
                reply != null ? reply.getMessage() : null,
                reply != null ? reply.getAnsweredAt() : null,
                call != null ? call.getMentor() : null,
                call != null ? call.getStartsAt() : null,
                call != null ? call.getDuration() : null,
                call != null ? call.getMeetingURL() : null);
    }
}
