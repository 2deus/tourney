package com.dongseo.server_hello.event;

import java.time.LocalDateTime;

// what P1-P4 send back. A separate record, so the JSON never depends on the entity's internals
public record EventResponse(
        Long id,
        String name,
        String game,
        int spotsLeft,
        String teamA,           // null for an event without teams
        String teamB,
        LocalDateTime startTime,
        LocalDateTime endTime
) {
    public static EventResponse from(Event e) {
        return new EventResponse(e.getId(), e.getName(), e.getGame(), e.getSpotsLeft(),
                e.getTeamA(), e.getTeamB(), e.getStartTime(), e.getEndTime());
    }
}
