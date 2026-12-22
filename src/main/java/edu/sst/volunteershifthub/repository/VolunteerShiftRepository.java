package edu.sst.volunteershifthub.repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import edu.sst.volunteershifthub.entity.VolunteerShift;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

public interface VolunteerShiftRepository extends JpaRepository<VolunteerShift, Long> {
    String LIST_VISIBILITY = """
            (s.owner.account.id = :accountId
             or (s.event.status = PUBLISHED and s.status = OPEN and s.startsAt > :now))
            """;

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from VolunteerShift s where s.id = :id")
    Optional<VolunteerShift> lockById(@Param("id") long id);

    @Query("select s from VolunteerShift s where " + LIST_VISIBILITY + " order by s.id")
    List<VolunteerShift> findVisible(@Param("accountId") long accountId, @Param("now") Instant now);

    @Query("select distinct s from VolunteerShift s where " + LIST_VISIBILITY
            + " and lower(:tag) member of s.causeTags order by s.id")
    List<VolunteerShift> findDistinctByTag(@Param("tag") String tag,
                                          @Param("accountId") long accountId, @Param("now") Instant now);

    @Query("select s from VolunteerShift s where s.owner.id = :ownerId and "
            + LIST_VISIBILITY + " order by s.id")
    List<VolunteerShift> findByOwner_Id(@Param("ownerId") long ownerId,
                                       @Param("accountId") long accountId, @Param("now") Instant now);

    @Query("""
            select s from VolunteerShift s
            where s.event.status = PUBLISHED and s.status = OPEN and s.startsAt > :now
              and s.startsAt >= :fromTime and s.startsAt < :toTime
              and (:tag = '' or :tag member of s.causeTags)
              and s.capacity > (select count(a) from Signup a where a.shift = s and a.status = CONFIRMED)
            """)
    Page<VolunteerShift> discover(@Param("tag") String tag, @Param("now") Instant now,
                                  @Param("fromTime") Instant fromTime, @Param("toTime") Instant toTime,
                                  Pageable page);
}
