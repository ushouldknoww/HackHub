package it.unicam.hackhub.model.dto.response;

import it.unicam.hackhub.model.Report;
import it.unicam.hackhub.model.enums.ReportResolution;
import it.unicam.hackhub.model.enums.Urgency;

import java.time.LocalDateTime;

public record ReportView(
        Long id,
        Long hackathonId,
        Long mentorId,
        Long participatingTeamId,
        String teamName,
        String reason,
        Urgency urgency,
        LocalDateTime createdAt,
        boolean resolved,
        ReportResolution resolution
) {
    public static ReportView from(Report report, String teamName) {
        return new ReportView(report.getId(), report.getHackathon(), report.getMentor(),
                report.getParticipatingTeam(), teamName, report.getReason(), report.getUrgency(), report.getCreatedAt(),
                report.isResolved(), report.getReportResolution());
    }
}
