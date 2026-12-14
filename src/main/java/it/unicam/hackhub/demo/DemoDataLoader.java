package it.unicam.hackhub.demo;

import it.unicam.hackhub.auth.AccountRole;
import it.unicam.hackhub.auth.AuthAccount;
import it.unicam.hackhub.auth.AuthAccountRepository;
import it.unicam.hackhub.model.Hackathon;
import it.unicam.hackhub.model.ParticipatingTeam;
import it.unicam.hackhub.model.Report;
import it.unicam.hackhub.model.StaffProfile;
import it.unicam.hackhub.model.Submission;
import it.unicam.hackhub.model.SupportRequest;
import it.unicam.hackhub.model.Team;
import it.unicam.hackhub.model.User;
import it.unicam.hackhub.model.enums.PayoutMethod;
import it.unicam.hackhub.model.enums.RankingPolicy;
import it.unicam.hackhub.model.enums.ReportResolution;
import it.unicam.hackhub.model.enums.Urgency;
import it.unicam.hackhub.model.valueobjs.Email;
import it.unicam.hackhub.model.valueobjs.Period;
import it.unicam.hackhub.ranking.RankingCandidate;
import it.unicam.hackhub.ranking.RankingService;
import it.unicam.hackhub.repository.HackathonRepository;
import it.unicam.hackhub.repository.ParticipatingTeamRepository;
import it.unicam.hackhub.repository.ReportRepository;
import it.unicam.hackhub.repository.StaffProfileRepository;
import it.unicam.hackhub.repository.SubmissionRepository;
import it.unicam.hackhub.repository.SupportRequestRepository;
import it.unicam.hackhub.repository.TeamRepository;
import it.unicam.hackhub.repository.UserRepository;
import it.unicam.hackhub.utils.builders.HackathonBuilder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

/**
 * Fills the in-memory database with a realistic set of hackathons, one per lifecycle phase, so the UI can be
 * explored right away. Active only with the {@code demo} profile; never part of the PostgreSQL deployment.
 */
@Component
@Profile("demo")
public class DemoDataLoader implements ApplicationRunner {

    public static final String DEMO_PASSWORD = "hackhub-demo-2026";
    private static final Logger log = LoggerFactory.getLogger(DemoDataLoader.class);

    private final AuthAccountRepository accounts;
    private final UserRepository users;
    private final StaffProfileRepository staffProfiles;
    private final TeamRepository teams;
    private final HackathonRepository hackathons;
    private final ParticipatingTeamRepository participatingTeams;
    private final SubmissionRepository submissions;
    private final ReportRepository reports;
    private final SupportRequestRepository supportRequests;
    private final RankingService rankingService;
    private final PasswordEncoder passwordEncoder;
    private final Clock clock;

    private String passwordHash;

    public DemoDataLoader(AuthAccountRepository accounts, UserRepository users, StaffProfileRepository staffProfiles,
                          TeamRepository teams, HackathonRepository hackathons,
                          ParticipatingTeamRepository participatingTeams, SubmissionRepository submissions,
                          ReportRepository reports, SupportRequestRepository supportRequests,
                          RankingService rankingService, PasswordEncoder passwordEncoder, Clock clock) {
        this.accounts = accounts;
        this.users = users;
        this.staffProfiles = staffProfiles;
        this.teams = teams;
        this.hackathons = hackathons;
        this.participatingTeams = participatingTeams;
        this.submissions = submissions;
        this.reports = reports;
        this.supportRequests = supportRequests;
        this.rankingService = rankingService;
        this.passwordEncoder = passwordEncoder;
        this.clock = clock;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (accounts.existsByUsernameIgnoreCase("organizer@hackhub.dev")) {
            return;
        }
        passwordHash = passwordEncoder.encode(DEMO_PASSWORD);
        LocalDateTime now = LocalDateTime.now(clock).truncatedTo(ChronoUnit.HOURS);

        StaffProfile organizer = staff("organizer@hackhub.dev", "Giulia", "Ferri");
        StaffProfile judge = staff("judge@hackhub.dev", "Marco", "Bianchi");
        StaffProfile mentor = staff("mentor@hackhub.dev", "Sara", "Conti");

        Team nightOwls = team("Night Owls", participant("alexbuilds", "Alex", "Morgan"),
                participant("samcodes", "Sam", "Rivera"));
        Team pixelPushers = team("Pixel Pushers", participant("riyadev", "Riya", "Patel"),
                participant("noahship", "Noah", "Kim"), participant("chloeux", "Chloe", "Martin"));
        Team nullPointers = team("Null Pointers", participant("lenarossi", "Lena", "Rossi"),
                participant("omarml", "Omar", "Haddad"));
        participant("jamiecodes", "Jamie", "Lee");

        // Registration open now.
        Hackathon climate = hackathon("Campus Climate Hack", "Sustainability", "Camerino, Polo Lodovici", false,
                "1500.00", 4, RankingPolicy.SCORE_DESC_THEN_EARLIEST_SUBMISSION,
                "Build a tool that helps the campus measure or cut its energy use. Any stack is welcome; "
                        + "the demo must run on real or realistic open data.",
                new Period(now.minusDays(3), now.plusDays(6)), new Period(now.plusDays(8), now.plusDays(10)),
                organizer, judge, mentor);
        register(climate, nightOwls, now.minusDays(2));
        register(climate, pixelPushers, now.minusDays(1));

        // Registration opens later.
        hackathon("Open Data Sprint", "Civic tech", null, true, "800.00", 3,
                RankingPolicy.SCORE_DESC_THEN_TEAM_REGISTRATION_ORDER,
                "Turn a public dataset from your city into something residents can actually use.",
                new Period(now.plusDays(2), now.plusDays(14)), new Period(now.plusDays(20), now.plusDays(21)),
                organizer, judge, mentor);

        // Running now.
        Hackathon fintech = hackathon("Fintech Night Build", "Fintech", null, true, "2000.00", 4,
                RankingPolicy.SCORE_DESC_THEN_MINOR_TEAM_SIZE_THEN_EARLIEST_SUBMISSION,
                "Design a budgeting feature for students who receive irregular income. "
                        + "Projects are judged on usefulness, clarity and code quality.",
                new Period(now.minusDays(10), now.minusDays(3)), new Period(now.minusHours(20), now.plusHours(28)),
                organizer, judge, mentor);
        ParticipatingTeam fintechOwls = register(fintech, nightOwls, now.minusDays(8));
        ParticipatingTeam fintechPixels = register(fintech, pixelPushers, now.minusDays(7));
        ParticipatingTeam fintechNull = register(fintech, nullPointers, now.minusDays(6));
        fintech.closeRegistration();
        fintech.start(now.minusHours(20));
        submit(fintech, fintechNull, now.minusHours(2), "Split-pay planner with income smoothing",
                "https://github.com/null-pointers/smooth-budget");
        supportRequests.save(new SupportRequest(fintech.getId(), fintechOwls.getId(), "Sandbox bank API keeps timing out",
                "Requests to the sandbox fail after 30 seconds since this morning. Is there a mock we can use?",
                Urgency.HIGH, now.minusHours(3)));
        reports.save(new Report(fintech.getId(), mentor.getId(), fintechPixels.getId(),
                "Repository history suggests most of the code was written before the event.", Urgency.MEDIUM,
                now.minusHours(5)));

        // Judging in progress.
        Hackathon accessibility = hackathon("Accessibility Jam", "Accessibility", "Ancona, Faculty of Engineering", false,
                "1000.00", 3, RankingPolicy.SCORE_DESC_THEN_EARLIEST_SUBMISSION,
                "Fix a real accessibility barrier in an open-source project and document the change.",
                new Period(now.minusDays(20), now.minusDays(12)), new Period(now.minusDays(5), now.minusDays(3)),
                organizer, judge, mentor);
        ParticipatingTeam a11yPixels = register(accessibility, pixelPushers, now.minusDays(18));
        ParticipatingTeam a11yNull = register(accessibility, nullPointers, now.minusDays(16));
        ParticipatingTeam a11yOwls = register(accessibility, nightOwls, now.minusDays(15));
        accessibility.closeRegistration();
        accessibility.start(now.minusDays(5));
        submit(accessibility, a11yPixels, now.minusDays(3).minusHours(4), "Screen-reader friendly timetable",
                "https://github.com/pixel-pushers/timetable-a11y").addEvaluation(8, "Clear problem statement and a solid fix.");
        submit(accessibility, a11yNull, now.minusDays(3).minusHours(2), "Keyboard navigation for a map widget",
                "https://github.com/null-pointers/map-keys");
        submit(accessibility, a11yOwls, now.minusDays(3).minusHours(1), "High-contrast theme generator",
                "https://github.com/night-owls/contrast-kit");
        accessibility.startEvaluation(now.minusDays(3));

        // Closed, with results.
        Hackathon gameJam = hackathon("Winter Game Jam", "Games", null, true, "500.00", 4,
                RankingPolicy.SCORE_DESC_THEN_EARLIEST_SUBMISSION,
                "Make a small game around the theme \"only one button\" in 48 hours.",
                new Period(now.minusDays(40), now.minusDays(32)), new Period(now.minusDays(30), now.minusDays(28)),
                organizer, judge, mentor);
        ParticipatingTeam jamOwls = register(gameJam, nightOwls, now.minusDays(38));
        ParticipatingTeam jamPixels = register(gameJam, pixelPushers, now.minusDays(36));
        ParticipatingTeam jamNull = register(gameJam, nullPointers, now.minusDays(35));
        gameJam.closeRegistration();
        gameJam.start(now.minusDays(30));
        submit(gameJam, jamOwls, now.minusDays(28).minusHours(5), "One Button Lighthouse",
                "https://github.com/night-owls/lighthouse").addEvaluation(9, "Polished and fun from the first second.");
        submit(gameJam, jamNull, now.minusDays(28).minusHours(1), "Gravity Toggle",
                "https://github.com/null-pointers/gravity-toggle").addEvaluation(9, "Great idea, slightly rough controls.");
        submit(gameJam, jamPixels, now.minusDays(28).minusHours(3), "Tap Tempo",
                "https://github.com/pixel-pushers/tap-tempo").addEvaluation(8, "Lovely art direction.");
        Report lateAssets = reports.save(new Report(gameJam.getId(), mentor.getId(), jamPixels.getId(),
                "Used a paid asset pack that the rules did not allow.", Urgency.LOW, now.minusDays(29)));
        jamPixels.applyPenalty(1, "Asset pack not allowed by the rules", lateAssets.getId(), now.minusDays(29));
        lateAssets.resolve(ReportResolution.POINT_DEDUCTION);
        gameJam.startEvaluation(now.minusDays(28));
        gameJam.close();
        gameJam.declareWinner(winnerOf(gameJam, List.of(jamOwls, jamPixels, jamNull)));

        log.info("Demo data loaded. Sign in with organizer@hackhub.dev, judge@hackhub.dev, mentor@hackhub.dev "
                + "or alexbuilds / riyadev / jamiecodes, password: {}", DEMO_PASSWORD);
    }

    private StaffProfile staff(String email, String name, String surname) {
        StaffProfile profile = staffProfiles.save(new StaffProfile(new Email(email), name, surname));
        accounts.save(new AuthAccount(email, passwordHash, AccountRole.STAFF, profile.getId()));
        return profile;
    }

    private User participant(String username, String name, String surname) {
        User user = users.save(new User(username, username + "@example.com", name, surname));
        accounts.save(new AuthAccount(username, passwordHash, AccountRole.PARTICIPANT, user.getId()));
        return user;
    }

    private Team team(String name, User leader, User... members) {
        Team team = new Team(name, leader.getId());
        for (User member : members) {
            team.addMember(member.getId());
        }
        return teams.save(team);
    }

    private Hackathon hackathon(String name, String type, String location, boolean online, String prize, int maxTeamSize,
                                RankingPolicy policy, String regulation, Period registration, Period event,
                                StaffProfile organizer, StaffProfile judge, StaffProfile mentor) {
        return hackathons.save(new HackathonBuilder()
                .buildName(name).buildType(type).buildLocation(location).buildOnline(online)
                .buildPrize(new BigDecimal(prize)).buildMaxTeamSize(maxTeamSize).buildRegulation(regulation)
                .buildDelivery("Public Git repository and a short demo video")
                .buildOrganizer(organizer.getId()).buildJudge(judge.getId()).buildMentors(List.of(mentor.getId()))
                .buildSubscriptionDates(registration).buildDates(event).buildRankingPolicy(policy)
                .build());
    }

    private ParticipatingTeam register(Hackathon hackathon, Team team, LocalDateTime at) {
        String slug = team.getName().toLowerCase().replace(' ', '-');
        return participatingTeams.save(new ParticipatingTeam(hackathon.getId(), team.getId(), team.getMemberIdsSnapshot(),
                slug + "@example.com", PayoutMethod.PAYPAL, slug + "@example.com", at));
    }

    private Submission submit(Hackathon hackathon, ParticipatingTeam team, LocalDateTime at, String summary, String url) {
        return submissions.save(new Submission(hackathon.getId(), team.getId(), summary, url, at));
    }

    private Long winnerOf(Hackathon hackathon, List<ParticipatingTeam> participants) {
        List<RankingCandidate> candidates = new ArrayList<>();
        for (ParticipatingTeam participant : participants) {
            Submission submission = submissions.findAll().stream()
                    .filter(candidate -> candidate.getParticipatingTeam().equals(participant.getId()))
                    .findFirst().orElseThrow();
            candidates.add(new RankingCandidate(participant.getId(), participant.getTeam(), null,
                    submission.getScore(), participant.getTotalPenaltyPoints(), submission.getSubmittedAt(),
                    participant.getRegisteredAt(), participant.getTeamSize()));
        }
        return rankingService.rank(hackathon.getRankingPolicy(), candidates).get(0).participatingTeamId();
    }
}
