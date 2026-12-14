package com.dongseo.server_hello.event;

import com.dongseo.server_hello.error.BadRequestException;
import com.dongseo.server_hello.error.ConflictException;
import com.dongseo.server_hello.error.NotFoundException;
import com.dongseo.server_hello.signup.SignupRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Objects;

// the event rules that need code. Rule D (admin only) is not here: SecurityConfig refuses
// a USER before any of this runs
@Service
public class EventService {
    private final EventRepository eventRepository;
    private final SignupRepository signupRepository;

    public EventService(EventRepository eventRepository, SignupRepository signupRepository) {
        this.eventRepository = eventRepository;
        this.signupRepository = signupRepository;
    }

    // P1. the request was already validated (@Valid), so every field here is usable
    @Transactional
    public Event create(EventRequest req) {
        return eventRepository.save(new Event(req.name(), req.game(), req.spotsLeft(),
                req.teamA(), req.teamB(), req.startTime(), req.endTime()));
    }

    // P2. no game -> every event. A search that matches nothing is still a success: 200 with [], never 404
    @Transactional(readOnly = true)
    public List<Event> list(String game) {
        if (game == null) {
            return eventRepository.findAllByOrderByStartTime();
        }
        String g = game.strip();
        if (g.isEmpty() || g.length() > 50) {           // "?game=" or "?game=   " or longer than the column
            throw new BadRequestException("game filter must be 1 to 50 characters");
        }
        return eventRepository.findByGameIgnoreCaseOrderByStartTime(g);
    }

    // P3, and the first step of the sign-up endpoints
    @Transactional(readOnly = true)
    public Event get(Long id) {
        return eventRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("event " + id + " not found"));
    }

    // P4: replace every field. The row is locked (SELECT ... FOR UPDATE) so a sign-up taking a spot
    // at the same moment waits, instead of its spotsLeft change being overwritten.
    // no save() call: the entity is managed, so Hibernate writes the changes when the transaction commits
    @Transactional
    public Event update(Long id, EventRequest req) {
        Event event = lock(id);
        // existing sign-ups chose one of the current teams (rule B); new teams would leave them pointing at nothing
        boolean teamsChange = !Objects.equals(event.getTeamA(), req.teamA())
                           || !Objects.equals(event.getTeamB(), req.teamB());
        if (teamsChange && signupRepository.existsByPlayingInId(id)) {
            throw new ConflictException("event " + id + " has entries, so its teams cannot change");
        }
        event.update(req.name(), req.game(), req.spotsLeft(),
                req.teamA(), req.teamB(), req.startTime(), req.endTime());
        return event;
    }

    // P5. locked first, so no sign-up can be added between the check and the delete
    @Transactional
    public void delete(Long id) {
        Event event = lock(id);
        if (signupRepository.existsByPlayingInId(id)) {
            throw new ConflictException("event " + id + " still has entries");
        }
        eventRepository.delete(event);
    }

    private Event lock(Long id) {
        return eventRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new NotFoundException("event " + id + " not found"));
    }
}
