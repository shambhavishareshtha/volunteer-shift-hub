package edu.sst.volunteershifthub.repository;

import java.util.List;
import java.util.Optional;

import edu.sst.volunteershifthub.entity.OrganizerProfile;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

public interface OrganizerProfileRepository extends JpaRepository<OrganizerProfile, Long> {
    @Query("select p from OrganizerProfile p where p.email = lower(:email)")
    Optional<OrganizerProfile> findByEmailIgnoreCase(@Param("email") String email);
    Optional<OrganizerProfile> findByAccount_Id(long accountId);

    @Query("select distinct p from OrganizerProfile p where lower(:tag) member of p.causeTags order by p.id")
    List<OrganizerProfile> findDistinctByTag(@Param("tag") String tag);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from OrganizerProfile p where p.id = :id")
    Optional<OrganizerProfile> lockById(@Param("id") long id);
}
