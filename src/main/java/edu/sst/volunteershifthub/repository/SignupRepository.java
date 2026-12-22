package edu.sst.volunteershifthub.repository;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import edu.sst.volunteershifthub.entity.Signup;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

public interface SignupRepository extends JpaRepository<Signup, Long> {
    interface ShiftCount {
        long getShiftId();
        long getConfirmed();
    }

    boolean existsByShift_IdAndVolunteer_Id(long shiftId, long volunteerId);
    boolean existsByShift_IdAndVolunteer_IdAndStatus(long shiftId, long volunteerId, Signup.Status status);
    long countByShift_IdAndStatus(long shiftId, Signup.Status status);
    List<Signup> findAllByShift_IdAndStatusOrderByIdAsc(long shiftId, Signup.Status status);
    Optional<Signup> findByIdAndShift_IdAndVolunteer_Id(long id, long shiftId, long volunteerId);

    @Query("""
            select a.shift.id as shiftId, count(a) as confirmed from Signup a
            where a.status = CONFIRMED and a.shift.id in :shiftIds group by a.shift.id
            """)
    List<ShiftCount> countConfirmed(@Param("shiftIds") Collection<Long> shiftIds);

    @EntityGraph(attributePaths = {"shift", "volunteer"})
    Page<Signup> findByShift_Id(long shiftId, Pageable page);

    @EntityGraph(attributePaths = {"shift", "volunteer"})
    Page<Signup> findByVolunteer_Id(long volunteerId, Pageable page);

    @EntityGraph(attributePaths = {"shift", "volunteer"})
    @Query("""
            select a from Signup a
            where a.volunteer.id = :volunteerId and a.status = CONFIRMED
              and a.shift.status = OPEN and a.shift.startsAt > :now
            """)
    Page<Signup> upcoming(@Param("volunteerId") long volunteerId, @Param("now") Instant now, Pageable page);
}
