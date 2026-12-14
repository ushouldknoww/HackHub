package it.unicam.hackhub.service;

import it.unicam.hackhub.exception.DomainException;
import it.unicam.hackhub.exception.ForbiddenOperationException;
import it.unicam.hackhub.exception.NotFoundException;
import it.unicam.hackhub.model.ParticipatingTeam;
import it.unicam.hackhub.model.Report;
import it.unicam.hackhub.model.dto.requestdto.ApplySanctionDTO;
import it.unicam.hackhub.model.dto.requestdto.CreateReportDTO;
import it.unicam.hackhub.model.dto.response.ReportView;
import it.unicam.hackhub.model.enums.HackathonStatus;
import it.unicam.hackhub.model.enums.ReportResolution;
import it.unicam.hackhub.repository.HackathonRepository;
import it.unicam.hackhub.repository.ParticipatingTeamRepository;
import it.unicam.hackhub.repository.ReportRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/** Moderation: mentors report teams during the event, the organizer resolves reports with sanctions. */
@Service
public class ReportService {

    private final HackathonRepository hackathonRepository;
    private final ParticipatingTeamRepository participatingTeamRepository;
    private final ReportRepository reportRepository;
    private final TeamNameResolver teamNames;
    private final Clock clock;

    public ReportService(HackathonRepository hackathonRepository,
                         ParticipatingTeamRepository participatingTeamRepository,
                         ReportRepository reportRepository,
                         TeamNameResolver teamNames,
                         Clock clock) {
        this.hackathonRepository = hackathonRepository;
        this.participatingTeamRepository = participatingTeamRepository;
        this.reportRepository = reportRepository;
        this.teamNames = teamNames;
        this.clock = clock;
    }

    @Transactional
    public ReportView createReport(Long staffProfileId, Long hackathonId, Long participatingTeamId, CreateReportDTO dto) {
        if (!hackathonRepository.existsMentor(hackathonId, staffProfileId)) {
            throw new ForbiddenOperationException("Only a mentor of this hackathon can report a team");
        }
        if (hackathonRepository.requireStatus(hackathonId) != HackathonStatus.RUNNING) {
            throw new DomainException("Teams can be reported only while the hackathon is running");
        }
        requireParticipatingTeam(participatingTeamId, hackathonId);

        Report report = new Report(hackathonId, staffProfileId, participatingTeamId, dto.getReason().trim(),
                dto.getUrgency(), LocalDateTime.now(clock));
        return ReportView.from(reportRepository.save(report), teamNames.byParticipatingTeamId(participatingTeamId));
    }

    @Transactional(readOnly = true)
    public List<ReportView> getReports(Long staffProfileId, Long hackathonId) {
        requireOrganizer(hackathonId, staffProfileId);
        List<Report> reports = reportRepository.findByHackathonId(hackathonId);
        Map<Long, String> names = teamNames.byParticipatingTeamId(
                reports.stream().map(Report::getParticipatingTeam).distinct().toList());
        return reports.stream().map(report -> ReportView.from(report, names.get(report.getParticipatingTeam()))).toList();
    }

    @Transactional(readOnly = true)
    public ReportView getReportDetails(Long staffProfileId, Long hackathonId, Long reportId) {
        requireOrganizer(hackathonId, staffProfileId);
        Report report = requireReport(reportId, hackathonId);
        return ReportView.from(report, teamNames.byParticipatingTeamId(report.getParticipatingTeam()));
    }

    @Transactional
    public void applySanction(Long staffProfileId, Long hackathonId, Long reportId, ApplySanctionDTO dto) {
        if (dto.getSanctionType() == ReportResolution.POINT_DEDUCTION && (dto.getPoints() == null || dto.getPoints() <= 0)) {
            throw new IllegalArgumentException("A point deduction must remove at least one point");
        }
        Report report = requireOpenReportForModeration(staffProfileId, hackathonId, reportId);
        ParticipatingTeam team = requireParticipatingTeam(report.getParticipatingTeam(), hackathonId);

        switch (dto.getSanctionType()) {
            case POINT_DEDUCTION -> team.applyPenalty(dto.getPoints(), dto.getReason().trim(), report.getId(),
                    LocalDateTime.now(clock));
            case TEAM_DISQUALIFICATION -> team.disqualify();
            case NO_ACTION -> { }
        }
        report.resolve(dto.getSanctionType());
    }

    @Transactional
    public void archiveReport(Long staffProfileId, Long hackathonId, Long reportId) {
        requireOpenReportForModeration(staffProfileId, hackathonId, reportId).archive();
    }

    private Report requireOpenReportForModeration(Long staffProfileId, Long hackathonId, Long reportId) {
        requireOrganizer(hackathonId, staffProfileId);
        HackathonStatus status = hackathonRepository.requireStatus(hackathonId);
        if (status != HackathonStatus.RUNNING && status != HackathonStatus.IN_EVALUATION) {
            throw new DomainException("Reports can be resolved only while the hackathon is running or in evaluation");
        }
        Report report = requireReport(reportId, hackathonId);
        if (report.isResolved()) {
            throw new DomainException("The report has already been resolved");
        }
        return report;
    }

    private Report requireReport(Long reportId, Long hackathonId) {
        return reportRepository.findByIdAndHackathonId(reportId, hackathonId)
                .orElseThrow(() -> new NotFoundException("Report not found for this hackathon"));
    }

    private ParticipatingTeam requireParticipatingTeam(Long participatingTeamId, Long hackathonId) {
        return participatingTeamRepository.findByIdAndHackathonId(participatingTeamId, hackathonId)
                .orElseThrow(() -> new NotFoundException("Participating team not found for this hackathon"));
    }

    private void requireOrganizer(Long hackathonId, Long staffProfileId) {
        if (!hackathonRepository.existsOrganizer(hackathonId, staffProfileId)) {
            throw new ForbiddenOperationException("Only the organizer of this hackathon can manage reports");
        }
    }
}
