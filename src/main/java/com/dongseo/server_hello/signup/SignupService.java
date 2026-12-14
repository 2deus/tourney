package com.dongseo.server_hello.signup;

import com.dongseo.server_hello.account.AppUser;
import com.dongseo.server_hello.account.AppUserRepository;
import com.dongseo.server_hello.error.BadRequestException;
import com.dongseo.server_hello.error.ConflictException;
import com.dongseo.server_hello.error.ForbiddenException;
import com.dongseo.server_hello.error.NotFoundException;
import com.dongseo.server_hello.event.Event;
import com.dongseo.server_hello.event.EventRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

// rules A, B and C live here, not in SecurityConfig: each needs a row from the database
@Service
public class SignupService {
    private final SignupRepository signupRepository;
    private final EventRepository eventRepository;
    private final AppUserRepository appUserRepository;

    public SignupService(SignupRepository signupRepository, EventRepository eventRepository,
                         AppUserRepository appUserRepository) {
        this.signupRepository = signupRepository;
        this.eventRepository = eventRepository;
        this.appUserRepository = appUserRepository;
    }

    // C1. one transaction: the event row stays locked from the spot check until the commit,
    // so two players cannot both take the last spot (the second waits, then sees 0 and gets 409)
    @Transactional
    public Signup create(Long eventId, String username, String association) {
        AppUser owner = appUserRepository.findByUsername(username)     // the token's "sub", never the body
                .orElseThrow(() -> new NotFoundException("account " + username + " not found"));
        Event event = eventRepository.findByIdForUpdate(eventId)
                .orElseThrow(() -> new NotFoundException("event " + eventId + " not found"));

        String team = requireMatchingTeam(event, association);      // rule B: 400
        // one entry per player per event: switching teams is C5 on the entry you have, not a second entry.
        // Checked after the lock, so two clicks at once cannot both get in (the second sees the first's row)
        if (signupRepository.existsByPlayingInIdAndOwnerUsername(eventId, username)) {
            throw new ConflictException("you already have an entry in event " + eventId);
        }
        if (event.getSpotsLeft() <= 0) {                               // rule A: 409
            throw new ConflictException("no more spots left in the tournament");
        }
        event.takeSpot();                                              // written on commit (dirty checking)
        return signupRepository.save(new Signup(event, owner, team));
    }

    // C2 (anyone): who entered this event. 404 for a missing event, so "no such event" and "nobody yet" differ
    @Transactional(readOnly = true)
    public List<Signup> listForEvent(Long eventId) {
        if (!eventRepository.existsById(eventId)) {
            throw new NotFoundException("event " + eventId + " not found");
        }
        return signupRepository.findByEventIdWithOwner(eventId);
    }

    // C3: the caller's own sign-ups; [] for an account that has none
    @Transactional(readOnly = true)
    public List<Signup> listMine(String username) {
        return signupRepository.findByOwnerUsernameWithEvent(username);
    }

    // C4: 404 first, then rule C. The order matters: SecurityConfig cannot know who owns sign-up 7,
    // so the row has to be loaded before ownership can be checked
    @Transactional(readOnly = true)
    public Signup find(Long id, String username, boolean admin) {
        Signup signup = load(id);
        if (!admin && !signup.isOwnedBy(username)) {
            throw new ForbiddenException("entry " + id + " belongs to another user");     // rule C: 403
        }
        return signup;
    }

    // C5: owner only, admin included in "not the owner" (an admin may read or remove an entry, never play for
    // someone). Only the team changes; the event stays the same, so no spot is taken and rule A does not apply
    @Transactional
    public Signup update(Long id, String username, String association) {
        Signup signup = load(id);
        if (!signup.isOwnedBy(username)) {
            throw new ForbiddenException("entry " + id + " belongs to another user");     // rule C: 403
        }
        signup.changeAssociation(requireMatchingTeam(signup.getPlayingIn(), association));   // rule B: 400
        return signup;                                                 // written on commit (dirty checking)
    }

    // C6: owner or admin; the spot goes back to the event.
    // unlike C1 there is nothing to check before changing the count, so no lock is needed: both steps are
    // single SQL statements the database runs atomically (spots_left = spots_left + 1 reads the current value
    // itself, so it cannot overwrite a C1 that took a spot a moment ago)
    @Transactional
    public void delete(Long id, String username, boolean admin) {
        Signup signup = find(id, username, admin);                     // 404, then rule C
        if (signupRepository.deleteSignup(id) == 0) {                 // 0 rows: deleted by someone else just now
            throw new NotFoundException("entry " + id + " not found");
        }
        eventRepository.freeSpot(signup.getPlayingIn().getId());
    }

    private Signup load(Long id) {
        return signupRepository.findByIdWithEventAndOwner(id)
                .orElseThrow(() -> new NotFoundException("entry " + id + " not found"));
    }

    // rule B (C1 and C5). An event with teams needs one of them; an event without teams takes no association.
    // returns the team as the event spells it, so "NAVI" is stored as "navi"
    static String requireMatchingTeam(Event event, String association) {
        if (!event.hasTeams() && association == null) {
            return null;
        }
        String team = event.teamMatching(association);
        if (team == null) {
            throw new BadRequestException("entry must match either team listed in the event");
        }
        return team;
    }
}
