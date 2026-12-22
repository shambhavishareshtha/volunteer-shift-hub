package edu.sst.volunteershifthub.integration;

import java.net.http.HttpRequest;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.*;

import edu.sst.volunteershifthub.entity.Account.Role;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import static org.assertj.core.api.Assertions.*;
import static org.awaitility.Awaitility.await;

class ConcurrencyIT extends PostgresITSupport {
    @Autowired PlatformTransactionManager transactionManager;

    record Call(String path, String token) {}
    record Outcome(int status, String code) {
        static Outcome success(int status) { return new Outcome(status, ""); }
    }

    @Test
    void twoDifferentVolunteersCompeteForExactlyOneRemainingPlace() throws Exception {
        Fixture f = fixture(true, 2);
        User existing = user(Role.VOLUNTEER);
        User first = user(Role.VOLUNTEER);
        User second = user(Role.VOLUNTEER);
        String path = signupPath(f);
        request("POST", path, existing.token(), null, 201);

        List<Outcome> outcomes = race(f.shiftId(), new Call(path, first.token()), new Call(path, second.token()));
        assertThat(outcomes).containsExactlyInAnyOrder(Outcome.success(201), new Outcome(409, "SHIFT_FULL"));
        assertThat(confirmed(f.shiftId())).isEqualTo(2);
        assertThat(count("select count(*) from signups where shift_id = ? and volunteer_id in (?, ?)",
                f.shiftId(), first.id(), second.id())).isOne();
    }

    @Test
    void concurrentRequestsFromSameVolunteerCreateOnlyOneActiveSignup() throws Exception {
        Fixture f = fixture(true, 2);
        User volunteer = user(Role.VOLUNTEER);
        Call signup = new Call(signupPath(f), volunteer.token());

        List<Outcome> outcomes = race(f.shiftId(), signup, signup);
        assertThat(outcomes).containsExactlyInAnyOrder(Outcome.success(201), new Outcome(409, "DUPLICATE_SIGNUP"));
        assertThat(confirmed(f.shiftId())).isOne();
        assertThatThrownBy(() -> jdbc.update("""
                insert into signups(volunteer_id, shift_id, status, created_at) values (?, ?, 'CONFIRMED', now())
                """, volunteer.id(), f.shiftId())).isInstanceOf(DataIntegrityViolationException.class);
        assertThat(confirmed(f.shiftId())).isOne();
    }

    @Test
    void signupRacingWithOrganizerCancellationCannotLeaveAnActiveSignup() throws Exception {
        Fixture f = fixture(true, 2);
        User existing = user(Role.VOLUNTEER);
        User challenger = user(Role.VOLUNTEER);
        request("POST", signupPath(f), existing.token(), null, 201);

        List<Outcome> outcomes = race(f.shiftId(), new Call(signupPath(f), challenger.token()),
                new Call(cancelPath(f), f.organizer().token()));
        assertThat(outcomes.get(1)).isEqualTo(Outcome.success(200));
        Outcome join = outcomes.get(0);
        assertThat(join).isIn(Outcome.success(201), new Outcome(409, "SHIFT_NOT_ELIGIBLE"));
        assertThat(shiftStatus(f.shiftId())).isEqualTo("CANCELLED");
        assertThat(confirmed(f.shiftId())).isZero();
        int affected = join.status() == 201 ? 2 : 1;
        assertThat(count("select count(*) from signups where shift_id = ? and cancellation_reason = 'SHIFT_CANCELLED'",
                f.shiftId())).isEqualTo(affected);
        assertThat(notificationCount(f.shiftId())).isEqualTo(affected);
    }

    @Test
    void concurrentOrganizerCancellationNotifiesEachVolunteerExactlyOnce() throws Exception {
        Fixture f = fixture(true, 2);
        User first = user(Role.VOLUNTEER);
        User second = user(Role.VOLUNTEER);
        long firstId = request("POST", signupPath(f), first.token(), null, 201).path("id").asLong();
        long secondId = request("POST", signupPath(f), second.token(), null, 201).path("id").asLong();
        Call cancel = new Call(cancelPath(f), f.organizer().token());

        assertThat(race(f.shiftId(), cancel, cancel)).containsExactly(Outcome.success(200), Outcome.success(200));
        assertThat(shiftStatus(f.shiftId())).isEqualTo("CANCELLED");
        assertThat(confirmed(f.shiftId())).isZero();
        assertThat(notificationCount(f.shiftId())).isEqualTo(2);
        assertThat(count("select count(*) from notifications where recipient_id = ? and signup_id = ?",
                first.id(), firstId)).isOne();
        assertThat(count("select count(*) from notifications where recipient_id = ? and signup_id = ?",
                second.id(), secondId)).isOne();
        request("POST", cancel.path(), cancel.token(), null, 200);
        assertThat(notificationCount(f.shiftId())).isEqualTo(2);
    }

    @Test
    void exhaustedDatabaseLockWaitReturnsRetryableConflict() throws Exception {
        Fixture f = fixture(true, 1);
        User volunteer = user(Role.VOLUNTEER);
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            jdbc.queryForObject("select id from volunteer_shifts where id = ? for update", Long.class, f.shiftId());
            assertThatCode(() -> assertThat(request("POST", signupPath(f), volunteer.token(), null, 409)
                    .path("code").asText()).isEqualTo("RESOURCE_BUSY")).doesNotThrowAnyException();
        });
        assertThat(confirmed(f.shiftId())).isZero();
    }

    @Test
    void failureOnSecondNotificationRollsBackShiftSignupsAndFirstNotification() throws Exception {
        Fixture f = fixture(true, 2);
        User first = user(Role.VOLUNTEER);
        User second = user(Role.VOLUNTEER);
        long firstId = request("POST", signupPath(f), first.token(), null, 201).path("id").asLong();
        long secondId = request("POST", signupPath(f), second.token(), null, 201).path("id").asLong();
        assertThat(firstId).isLessThan(secondId);

        jdbc.execute("alter table notifications add constraint test_reject_second_notification check (signup_id <> "
                + secondId + ")");
        try {
            assertThat(request("POST", cancelPath(f), f.organizer().token(), null, 500).path("code").asText())
                    .isEqualTo("INTERNAL_ERROR");
            assertThat(shiftStatus(f.shiftId())).isEqualTo("OPEN");
            assertThat(confirmed(f.shiftId())).isEqualTo(2);
            assertThat(count("select count(*) from signups where shift_id = ? and cancelled_at is not null",
                    f.shiftId())).isZero();
            assertThat(notificationCount(f.shiftId())).isZero();
        } finally {
            jdbc.execute("alter table notifications drop constraint test_reject_second_notification");
        }
        request("POST", cancelPath(f), f.organizer().token(), null, 200);
        assertThat(confirmed(f.shiftId())).isZero();
        assertThat(notificationCount(f.shiftId())).isEqualTo(2);
    }

    private static String signupPath(Fixture f) {
        return "/api/listings/" + f.shiftId() + "/signups";
    }

    private static String cancelPath(Fixture f) {
        return "/api/listings/" + f.shiftId() + "/cancel";
    }

    private String shiftStatus(long shiftId) {
        return jdbc.queryForObject("select status from volunteer_shifts where id = ?", String.class, shiftId);
    }

    private int confirmed(long shiftId) {
        return count("select count(*) from signups where shift_id = ? and status = 'CONFIRMED'", shiftId);
    }

    private int notificationCount(long shiftId) {
        return count("select count(*) from notifications n join signups s on s.id = n.signup_id where s.shift_id = ?", shiftId);
    }

    private List<Outcome> race(long shiftId, Call first, Call second) throws Exception {
        ExecutorService workers = Executors.newFixedThreadPool(2);
        try {
            List<Future<Outcome>> futures = new TransactionTemplate(transactionManager).execute(status -> {
                int coordinator = jdbc.queryForObject("select pg_backend_pid()", Integer.class);
                jdbc.queryForObject("select id from volunteer_shifts where id = ? for update", Long.class, shiftId);
                Future<Outcome> firstResult = workers.submit(() -> attempt(first));
                Future<Outcome> secondResult = workers.submit(() -> attempt(second));

                // The HTTP handlers have their own transactions. Release the row only when PostgreSQL
                // sees two distinct backends waiting directly or indirectly behind the coordinator.
                await().atMost(Duration.ofSeconds(3)).pollInterval(Duration.ofMillis(20))
                        .until(() -> waitingBehind(coordinator) == 2);
                return List.of(firstResult, secondResult);
            });
            return List.of(futures.get(0).get(12, TimeUnit.SECONDS), futures.get(1).get(12, TimeUnit.SECONDS));
        } finally {
            workers.shutdownNow();
            assertThat(workers.awaitTermination(10, TimeUnit.SECONDS)).isTrue();
        }
    }

    private Outcome attempt(Call call) throws Exception {
        var response = send("POST", call.path(), call.token(), null, HttpRequest.BodyPublishers.noBody());
        return new Outcome(response.statusCode(), json.readTree(response.body()).path("code").asText());
    }

    private int waitingBehind(int coordinator) {
        return count("""
                with recursive waiting(pid) as (
                    select cast(? as integer)
                    union
                    select a.pid from pg_stat_activity a join waiting w on w.pid = any(pg_blocking_pids(a.pid))
                    where a.datname = current_database()
                )
                select count(*) - 1 from waiting
                """, coordinator);
    }
}
