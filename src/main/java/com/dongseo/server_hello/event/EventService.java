package com.dongseo.server_hello.event;

import com.dongseo.server_hello.error.BadRequestException;
import com.dongseo.server_hello.error.NotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

// the event rules that need code. Rule D (admin only) is not here: SecurityConfig refuses
// a USER before any of this runs
@Service
public class EventService {
    private final EventRepository eventRepository;

    public EventService(EventRepository eventRepository) {
        this.eventRepository = eventRepository;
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

    // P3, and the first step of P4/P5 and of the sign-up endpoints
    @Transactional(readOnly = true)
    public Event get(Long id) {
        return eventRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("event " + id + " not found"));
    }
}
