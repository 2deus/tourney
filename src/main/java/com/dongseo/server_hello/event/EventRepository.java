package com.dongseo.server_hello.event;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface EventRepository extends JpaRepository<Event, Long> {
    // P2 without a filter: every event, soonest first
    List<Event> findAllByOrderByStartTime();

    // P2 with ?game=: "cs2" finds "CS2"
    List<Event> findByGameIgnoreCaseOrderByStartTime(String game);

    // SELECT ... FOR UPDATE: another transaction locking the same event waits until this one commits.
    // C1 and C6 change spotsLeft and P5 deletes the event, so they lock it first and cannot interleave.
    // only works inside @Transactional
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT e FROM Event e WHERE e.id = :id")
    Optional<Event> findByIdForUpdate(@Param("id") Long id);
}
