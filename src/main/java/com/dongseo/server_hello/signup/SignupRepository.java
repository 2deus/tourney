package com.dongseo.server_hello.signup;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

// JOIN FETCH loads the sign-up and the related row in the same select. Without it, reading
// signup.getOwner() for each of N sign-ups would run N extra selects (the "N+1" problem),
// and with open-in-view=false it would fail outright once the transaction has ended
public interface SignupRepository extends JpaRepository<Signup, Long> {
    // P5: an event that still has sign-ups cannot be deleted (409)
    boolean existsByPlayingInId(Long eventId);

    // C1: one entry per player per event (a second one is 409, whichever team it names)
    boolean existsByPlayingInIdAndOwnerUsername(Long eventId, String username);

    // every query fetches both the event and the owner: SignupResponse shows the event's name and the owner's username

    // C2: who entered this event, in the order they joined
    @Query("SELECT s FROM Signup s JOIN FETCH s.owner JOIN FETCH s.playingIn WHERE s.playingIn.id = :eventId ORDER BY s.createdAt, s.id")
    List<Signup> findByEventIdWithOwner(@Param("eventId") Long eventId);

    // C3: the logged-in user's sign-ups, with the event each one is for
    @Query("SELECT s FROM Signup s JOIN FETCH s.playingIn JOIN FETCH s.owner WHERE s.owner.username = :username ORDER BY s.createdAt, s.id")
    List<Signup> findByOwnerUsernameWithEvent(@Param("username") String username);

    // C6: one DELETE statement; returns how many rows it removed (0 if the entry was already gone)
    // flush/clear: write pending changes first, then forget loaded entities, so a later read in the same
    // transaction sees the new value instead of Hibernate's old in-memory copy
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("DELETE FROM Signup s WHERE s.id = :id")
    int deleteSignup(@Param("id") Long id);

    // C4, C5, C6: one sign-up with both sides, so the service can check rule C (owner) and rule B (event's teams)
    @Query("SELECT s FROM Signup s JOIN FETCH s.playingIn JOIN FETCH s.owner WHERE s.id = :id")
    Optional<Signup> findByIdWithEventAndOwner(@Param("id") Long id);
}
