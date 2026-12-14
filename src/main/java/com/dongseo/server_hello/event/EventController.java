package com.dongseo.server_hello.event;

import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.util.List;

// HTTP only: read the request, call the service, shape the response. Who may call what is in SecurityConfig
@RestController
@RequestMapping("/api/event")
public class EventController {
    private final EventService eventService;

    public EventController(EventService eventService) {
        this.eventService = eventService;
    }

    // P1 (ADMIN): 201, the new event, and a Location header pointing at P3 for it
    @PostMapping
    public ResponseEntity<EventResponse> create(@Valid @RequestBody EventRequest req) {
        Event event = eventService.create(req);
        return ResponseEntity
                .created(URI.create("/api/event/" + event.getId()))
                .body(EventResponse.from(event));
    }

    // P2 (anyone): every event, or only one game's with ?game=cs1.6 (case is ignored)
    @SecurityRequirements()     // public: no padlock in Swagger
    @GetMapping
    public List<EventResponse> list(@RequestParam(required = false) String game) {
        return eventService.list(game).stream()
                .map(EventResponse::from)
                .toList();
    }

    // P3 (anyone)
    @SecurityRequirements()     // public: no padlock in Swagger
    @GetMapping("/{id}")
    public EventResponse get(@PathVariable Long id) {
        return EventResponse.from(eventService.get(id));
    }

    // P4 (ADMIN): replace the whole event, 200 with the new state
    @PutMapping("/{id}")
    public EventResponse replace(@PathVariable Long id, @Valid @RequestBody EventRequest req) {
        return EventResponse.from(eventService.update(id, req));
    }

    // P5 (ADMIN): 204 with no body; 409 while the event still has sign-ups
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id) {
        eventService.delete(id);
    }
}
