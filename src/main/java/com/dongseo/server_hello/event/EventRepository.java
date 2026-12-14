package com.dongseo.server_hello.event;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface EventRepository extends JpaRepository<Event, Long> {
    // P2 without a filter: every event, soonest first
    List<Event> findAllByOrderByStartTime();

    // P2 with ?game=: "cs2" finds "CS2"
    List<Event> findByGameIgnoreCaseOrderByStartTime(String game);

    // C6: give one spot back in a single UPDATE. The database computes spots_left + 1 from the current row,
    // so no lock or earlier read is needed
    // flush/clear: write pending changes first, then forget loaded entities, so a later read in the same
    // transaction sees the new value instead of Hibernate's old in-memory copy
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("UPDATE Event e SET e.spotsLeft = e.spotsLeft + 1 WHERE e.id = :id")
    int freeSpot(@Param("id") Long id);

    // SELECT ... FOR UPDATE: another transaction locking the same event waits until this one commits.
    // C1 and C6 change spotsLeft and P5 deletes the event, so they lock it first and cannot interleave.
    // only works inside @Transactional
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT e FROM Event e WHERE e.id = :id")
    Optional<Event> findByIdForUpdate(@Param("id") Long id);
}
