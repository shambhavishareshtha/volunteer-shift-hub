package edu.sst.volunteershifthub.repository;

import java.time.Instant;
import java.util.Optional;

import edu.sst.volunteershifthub.entity.Event;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

public interface EventRepository extends JpaRepository<Event, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select e from Event e where e.id = :id")
    Optional<Event> lockById(@Param("id") long id);

    Page<Event> findByOwner_Account_Id(long accountId, Pageable page);

    @Query("""
            select e from Event e
            where e.status = PUBLISHED and (:tag = '' or :tag member of e.causeTags)
              and (:filterDates = false or exists (
                  select s.id from VolunteerShift s
                  where s.event = e and s.status = OPEN and s.startsAt > :now
                    and s.startsAt >= :fromTime and s.startsAt < :toTime
              ))
            """)
    Page<Event> discover(@Param("tag") String tag, @Param("filterDates") boolean filterDates,
                         @Param("now") Instant now, @Param("fromTime") Instant fromTime,
                         @Param("toTime") Instant toTime, Pageable page);
}
