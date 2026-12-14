package it.unicam.hackhub;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * End-to-end tests through the HTTP API (security filters, controllers, services, H2 database).
 * A controllable clock replaces the system clock so that a full hackathon lifecycle can be played in seconds.
 */
@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = "hackhub.staff-registration-key=" + ApiWorkflowIntegrationTest.STAFF_KEY)
class ApiWorkflowIntegrationTest {

    static final String STAFF_KEY = "integration-test-staff-provisioning-key";
    private static final String PASSWORD = "a-long-test-password";
    private static final Instant BASE_TIME = Instant.parse("2030-01-10T09:00:00Z");
    private static final MutableClock CLOCK = new MutableClock(BASE_TIME, ZoneId.of("Europe/Rome"));
    private static final AtomicInteger CLIENT_SEQUENCE = new AtomicInteger();

    @TestConfiguration
    static class TestClockConfig {
        @Bean
        @Primary
        Clock testClock() {
            return CLOCK;
        }
    }

    @Autowired
    private MockMvc mockMvc;

    /** Unique per test, so data created by other tests in the shared in-memory database never collides. */
    private String run;

    @BeforeEach
    void resetClock() {
        CLOCK.setInstant(BASE_TIME);
        run = UUID.randomUUID().toString().substring(0, 8);
    }

    @Test
    void fullLifecycleDeclaresTheLeaderboardLeaderAsWinnerAndPaysThePrize() throws Exception {
        Actor organizer = registerStaff("organizer");
        Actor judge = registerStaff("judge");
        Actor mentor = registerStaff("mentor");
        Actor alice = registerParticipant("alice");
        Actor bob = registerParticipant("bob");

        // The judge email is typed with different capitalization: it must still resolve to the judge profile.
        long hackathonId = createHackathon(organizer, judge.email.toUpperCase(), mentor.email);

        // Only the organizer may drive the lifecycle; anonymous callers are rejected before reaching the API.
        perform(post("/api/hackathons/{id}/close-registration", hackathonId), judge).andExpect(status().isForbidden());
        mockMvc.perform(post("/api/hackathons/{id}/close-registration", hackathonId)).andExpect(status().isUnauthorized());
        perform(post("/api/hackathons/{id}/start", hackathonId), alice).andExpect(status().isForbidden());

        createTeam(alice, "Alice " + run);
        createTeam(bob, "Bob " + run);
        long alicePt = registerTeam(alice, hackathonId, "IBAN", "IT60X0542811101000000123456");
        long bobPt = registerTeam(bob, hackathonId, "PAYPAL", "bob-" + run + "@example.com");
        perform(json(post("/api/hackathons/{id}/register", hackathonId),
                registrationBody("IBAN", "IT60X0542811101000000123456")), alice)
                .andExpect(status().isConflict());

        mockMvc.perform(get("/api/hackathons/{id}/leaderboard", hackathonId)).andExpect(status().isConflict());

        perform(post("/api/hackathons/{id}/close-registration", hackathonId), organizer).andExpect(status().isNoContent());
        perform(post("/api/hackathons/{id}/start", hackathonId), organizer).andExpect(status().isConflict());

        CLOCK.advance(Duration.ofDays(2).plusHours(1));
        perform(post("/api/hackathons/{id}/start", hackathonId), organizer).andExpect(status().isNoContent());

        perform(get("/api/hackathons/{id}/participation", hackathonId), alice)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(alicePt))
                .andExpect(jsonPath("$.submitted").value(false));
        long aliceSubmission = submit(alice, hackathonId);
        perform(get("/api/hackathons/{id}/participation", hackathonId), alice)
                .andExpect(jsonPath("$.submitted").value(true));
        CLOCK.advance(Duration.ofMinutes(10));
        long bobSubmission = submit(bob, hackathonId);

        // Moderation: only mentors report, only the organizer sanctions. Alice loses 2 points.
        perform(json(post("/api/hackathons/{id}/reports/participating-teams/{pt}", hackathonId, alicePt),
                "{\"reason\":\"Reused a project built before the event\",\"urgency\":\"HIGH\"}"), judge)
                .andExpect(status().isForbidden());
        long reportId = idOf(perform(json(post("/api/hackathons/{id}/reports/participating-teams/{pt}", hackathonId, alicePt),
                "{\"reason\":\"Reused a project built before the event\",\"urgency\":\"HIGH\"}"), mentor)
                .andExpect(status().isCreated()));
        perform(json(post("/api/hackathons/{id}/reports/{report}/sanction", hackathonId, reportId),
                "{\"sanctionType\":\"POINT_DEDUCTION\",\"reason\":\"Pre-built code\",\"points\":2}"), organizer)
                .andExpect(status().isNoContent());
        // A report closed with no action needs no "points" field.
        long dismissedReport = idOf(perform(json(post("/api/hackathons/{id}/reports/participating-teams/{pt}", hackathonId, bobPt),
                "{\"reason\":\"Suspected plagiarism\",\"urgency\":\"LOW\"}"), mentor)
                .andExpect(status().isCreated()));
        perform(json(post("/api/hackathons/{id}/reports/{report}/sanction", hackathonId, dismissedReport),
                "{\"sanctionType\":\"NO_ACTION\",\"reason\":\"Original work\"}"), organizer)
                .andExpect(status().isNoContent());

        CLOCK.advance(Duration.ofDays(1));
        perform(post("/api/hackathons/{id}/start-evaluation", hackathonId), judge).andExpect(status().isNoContent());
        perform(get("/api/hackathons/{id}/submissions", hackathonId), judge)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)));

        evaluate(judge, hackathonId, aliceSubmission, 9);
        perform(post("/api/hackathons/{id}/evaluations/confirm", hackathonId), judge).andExpect(status().isConflict());
        evaluate(judge, hackathonId, bobSubmission, 8);
        perform(post("/api/hackathons/{id}/evaluations/confirm", hackathonId), judge).andExpect(status().isNoContent());

        // Alice: 9 - 2 = 7; Bob: 8. Bob must be both the declared winner and first on the leaderboard.
        perform(post("/api/hackathons/{id}/declare-winner", hackathonId), organizer)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.winnerParticipatingTeamId").value(bobPt))
                .andExpect(jsonPath("$.prizeStatus").value("NOT_PAID"));
        perform(post("/api/hackathons/{id}/declare-winner", hackathonId), organizer).andExpect(status().isConflict());

        mockMvc.perform(get("/api/hackathons/{id}/leaderboard", hackathonId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].participatingTeamId").value(bobPt))
                .andExpect(jsonPath("$[0].winner").value(true))
                .andExpect(jsonPath("$[0].finalScore").value(8))
                .andExpect(jsonPath("$[1].participatingTeamId").value(alicePt))
                .andExpect(jsonPath("$[1].penaltyPoints").value(2))
                .andExpect(jsonPath("$[1].finalScore").value(7));

        perform(post("/api/hackathons/{id}/prize-payout", hackathonId), organizer)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
        perform(post("/api/hackathons/{id}/prize-payout", hackathonId), organizer).andExpect(status().isConflict());
    }

    @Test
    void teamLeaderFindsAndInvitesAParticipantWhoCanAcceptOnce() throws Exception {
        Actor leader = registerParticipant("leader");
        Actor invitee = registerParticipant("invitee");
        createTeam(leader, "Invite Team " + run);

        long inviteeId = idOf(perform(get("/api/users/search").param("username", invitee.username.toUpperCase()), leader)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value(invitee.username))
                .andExpect(jsonPath("$.email").doesNotExist()));

        perform(post("/api/invitations/invite/{id}", inviteeId), invitee).andExpect(status().isForbidden());
        long invitationId = idOf(perform(post("/api/invitations/invite/{id}", inviteeId), leader)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.teamName").value("Invite Team " + run)));
        perform(post("/api/invitations/invite/{id}", inviteeId), leader).andExpect(status().isConflict());

        perform(get("/api/invitations/{id}", invitationId), leader).andExpect(status().isNotFound());
        perform(get("/api/teams/mine"), invitee).andExpect(status().isNotFound());
        perform(post("/api/invitations/{id}/accept", invitationId), invitee).andExpect(status().isNoContent());
        perform(get("/api/teams/mine"), invitee)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Invite Team " + run))
                .andExpect(jsonPath("$.members", hasSize(2)));
        perform(post("/api/invitations/{id}/accept", invitationId), invitee).andExpect(status().isConflict());
        perform(get("/api/invitations/{id}", invitationId), invitee)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACCEPTED"));
    }

    @Test
    void errorsUseTheRightStatusCodes() throws Exception {
        Actor participant = registerParticipant("errors");

        mockMvc.perform(get("/api/hackathons/{id}", 987_654_321L)).andExpect(status().isNotFound());
        perform(get("/api/invitations/{id}", 987_654_321L), participant).andExpect(status().isNotFound());
        perform(get("/no-such-page"), participant).andExpect(status().isNotFound());
        perform(get("/api/hackathons/not-a-number"), participant).andExpect(status().isBadRequest());
        perform(json(post("/api/teams"), "{\"name\":\"\"}"), participant).andExpect(status().isBadRequest());
        perform(get("/actuator/prometheus"), participant).andExpect(status().isForbidden());
    }

    // ---------------------------------------------------------------- helpers

    private record Actor(String token, long id, String username, String email) { }

    private Actor registerStaff(String role) throws Exception {
        String email = role + "-" + run + "@example.com";
        String body = """
                {"email":"%s","name":"%s","surname":"Tester","password":"%s"}""".formatted(email, role, PASSWORD);
        String response = mockMvc.perform(json(post("/api/auth/staff/register"), body)
                        .header("X-Staff-Registration-Key", STAFF_KEY)
                        .with(uniqueClient()))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return new Actor(JsonPath.read(response, "$.accessToken"),
                ((Number) JsonPath.read(response, "$.subjectId")).longValue(), email, email);
    }

    private Actor registerParticipant(String name) throws Exception {
        String username = name + run;
        String email = username + "@example.com";
        String body = """
                {"username":"%s","email":"%s","name":"%s","surname":"Tester","password":"%s"}"""
                .formatted(username, email, name, PASSWORD);
        String response = mockMvc.perform(json(post("/api/auth/register"), body).with(uniqueClient()))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return new Actor(JsonPath.read(response, "$.accessToken"),
                ((Number) JsonPath.read(response, "$.subjectId")).longValue(), username, email);
    }

    private long createHackathon(Actor organizer, String judgeEmail, String mentorEmail) throws Exception {
        LocalDateTime now = LocalDateTime.now(CLOCK);
        String body = """
                {"name":"Campus Hack %s","type":"Software","regulation":"Build something useful.",
                 "online":true,"delivery":"Public repository URL","prize":500.00,"maxTeamSize":3,
                 "subscriptionDates":{"startAt":"%s","endAt":"%s"},
                 "dates":{"startAt":"%s","endAt":"%s"},
                 "judgeEmail":"%s","mentorEmails":["%s"],
                 "rankingPolicy":"SCORE_DESC_THEN_EARLIEST_SUBMISSION"}"""
                .formatted(run, now.minusHours(1), now.plusDays(1), now.plusDays(2), now.plusDays(3),
                        judgeEmail, mentorEmail);
        return idOf(perform(json(post("/api/hackathons"), body), organizer)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("IN_REGISTRATION")));
    }

    private void createTeam(Actor leader, String name) throws Exception {
        perform(json(post("/api/teams"), "{\"name\":\"" + name + "\"}"), leader).andExpect(status().isCreated());
    }

    private static String registrationBody(String method, String reference) {
        return """
                {"contactEmail":"team@example.com","payoutMethod":"%s","payoutRef":"%s"}""".formatted(method, reference);
    }

    private long registerTeam(Actor leader, long hackathonId, String method, String reference) throws Exception {
        return idOf(perform(json(post("/api/hackathons/{id}/register", hackathonId), registrationBody(method, reference)), leader)
                .andExpect(status().isCreated()));
    }

    private long submit(Actor member, long hackathonId) throws Exception {
        String body = """
                {"response":"Our project","responseURL":"https://example.com/%s"}""".formatted(member.username);
        return idOf(perform(json(post("/api/hackathons/{id}/submissions", hackathonId), body), member)
                .andExpect(status().isCreated()));
    }

    private void evaluate(Actor judge, long hackathonId, long submissionId, int score) throws Exception {
        perform(json(post("/api/hackathons/{id}/submissions/{sub}/evaluations", hackathonId, submissionId),
                "{\"score\":" + score + ",\"comment\":\"Solid work\"}"), judge)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.score").value(score));
    }

    private ResultActions perform(MockHttpServletRequestBuilder request, Actor actor) throws Exception {
        return mockMvc.perform(request.header(HttpHeaders.AUTHORIZATION, "Bearer " + actor.token()));
    }

    private static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, String body) {
        return request.contentType(MediaType.APPLICATION_JSON).content(body);
    }

    private static long idOf(ResultActions result) throws Exception {
        String response = result.andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(response, "$.id")).longValue();
    }

    /** Each registration comes from a different address so the per-IP sign-up rate limit is not hit. */
    private static RequestPostProcessor uniqueClient() {
        int n = CLIENT_SEQUENCE.incrementAndGet();
        String address = "10.%d.%d.%d".formatted((n >> 16) & 0xff, (n >> 8) & 0xff, n & 0xff);
        return request -> {
            request.setRemoteAddr(address);
            return request;
        };
    }
}
