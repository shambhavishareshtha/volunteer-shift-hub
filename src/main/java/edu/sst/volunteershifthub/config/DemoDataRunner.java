package edu.sst.volunteershifthub.config;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

import edu.sst.volunteershifthub.dto.AuthDtos.RegisterRequest;
import edu.sst.volunteershifthub.dto.EventDtos.SaveRequest;
import edu.sst.volunteershifthub.dto.OrganizerProfileCreateRequest;
import edu.sst.volunteershifthub.dto.VolunteerShiftCreateRequest;
import edu.sst.volunteershifthub.entity.Account.Role;
import edu.sst.volunteershifthub.security.Caller;
import edu.sst.volunteershifthub.service.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@ConditionalOnProperty(name = "vsh.demo.enabled", havingValue = "true")
class DemoDataRunner implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(DemoDataRunner.class);
    private static final String DEMO_PASSWORD = "DevOnly-Volunteer-2026";
    private static final List<String> TAGS = List.of("environment", "cleanup");

    private final JdbcTemplate jdbc;
    private final AuthService auth;
    private final OrganizerProfileService profiles;
    private final EventService events;
    private final VolunteerShiftService shifts;
    private final SignupService signups;
    private final Clock clock;

    DemoDataRunner(JdbcTemplate jdbc, AuthService auth, OrganizerProfileService profiles,
                   EventService events, VolunteerShiftService shifts, SignupService signups, Clock clock) {
        this.jdbc = jdbc;
        this.auth = auth;
        this.profiles = profiles;
        this.events = events;
        this.shifts = shifts;
        this.signups = signups;
        this.clock = clock;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        int inserted = jdbc.update("insert into demo_seed_runs(seed_name) values (?) on conflict do nothing",
                "volunteer-shift-hub-v1");
        if (inserted == 0) {
            return;
        }
        Caller organizer = account("Mira Coast", "demo.organizer", Role.ORGANIZER);
        Caller other = account("Avi Park", "demo.other-organizer", Role.ORGANIZER);
        Caller volunteer = account("Lea Shore", "demo.volunteer1", Role.VOLUNTEER);
        account("Sam Reed", "demo.volunteer2", Role.VOLUNTEER);
        account("Jo Dale", "demo.volunteer3", Role.VOLUNTEER);
        profiles.create(organizer, new OrganizerProfileCreateRequest("Harbor Helpers",
                "harbor@example.test", "Keep the waterfront welcoming.", TAGS));
        profiles.create(other, new OrganizerProfileCreateRequest("Oak Park Partners",
                "oak@example.test", "Maintain accessible green spaces.", List.of("parks")));
        events.create(other, new SaveRequest("Garden Planning", "A private planning session.", "Oak Park", List.of("parks")));
        long eventId = events.create(organizer, new SaveRequest("River Cleanup",
                "Pick up litter at the local river.", "River Park north entrance", TAGS)).id();
        events.publish(organizer, eventId);
        Instant starts = clock.instant().plus(7, ChronoUnit.DAYS);
        shift(organizer, eventId, "Two-place Cleanup", starts);
        long raceId = shift(organizer, eventId, "Final-place Cleanup", starts.plus(1, ChronoUnit.DAYS));
        signups.signup(volunteer, raceId);
        log.info("Development demo data prepared");
    }

    private Caller account(String name, String emailPrefix, Role role) {
        long id = auth.register(new RegisterRequest(name, emailPrefix + "@example.test", DEMO_PASSWORD, role)).id();
        return new Caller(id, role);
    }

    private long shift(Caller organizer, long eventId, String title, Instant starts) {
        return shifts.create(organizer, new VolunteerShiftCreateRequest(eventId, title,
                "Collect litter in pairs. Meet at the north entrance.", TAGS,
                starts, starts.plus(2, ChronoUnit.HOURS), 2)).id();
    }
}
