package com.dongseo.server_hello.event;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.dongseo.server_hello.error.BadRequestException;
import com.dongseo.server_hello.error.ConflictException;
import com.dongseo.server_hello.error.NotFoundException;
import com.dongseo.server_hello.signup.SignupRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.Optional;

// EventService alone: no Spring, no database. The repositories are Mockito fakes, so each test says
// exactly what the "database" answers and then checks what the service did with it
@ExtendWith(MockitoExtension.class)
class EventServiceTest {

    @Mock EventRepository eventRepository;
    @Mock SignupRepository signupRepository;
    @InjectMocks EventService service;          // new EventService(eventRepository, signupRepository)

    private static final LocalDateTime START = LocalDateTime.of(2027, 1, 10, 18, 0);

    private static Event winterCup() {          // like seed event 1: CS1.6, navi vs vitality
        return new Event("Winter Cup", "CS1.6", 8, "navi", "vitality", START, START.plusHours(4));
    }

    private static EventRequest request(String teamA, String teamB) {
        return new EventRequest("Winter Cup", "CS1.6", 8, teamA, teamB, START, START.plusHours(4));
    }

    // ---------- P5: delete ----------

    @Test
    void deleteWithEntriesIs409AndNothingDeleted() {            // P5 (R7 #6)
        Event event = winterCup();
        when(eventRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(event));
        when(signupRepository.existsByPlayingInId(1L)).thenReturn(true);

        assertThatThrownBy(() -> service.delete(1L))
                .isInstanceOf(ConflictException.class)
                .hasMessage("event 1 still has entries");
        verify(eventRepository, never()).delete(any());
    }

    @Test
    void deleteWithoutEntriesDeletesTheLockedRow() {            // P5 success
        Event event = winterCup();
        when(eventRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(event));
        when(signupRepository.existsByPlayingInId(1L)).thenReturn(false);

        service.delete(1L);

        verify(eventRepository).delete(event);
    }

    @Test
    void deleteMissingEventIs404() {
        when(eventRepository.findByIdForUpdate(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.delete(99L))
                .isInstanceOf(NotFoundException.class)
                .hasMessage("event 99 not found");
        verifyNoInteractions(signupRepository);
    }

    // ---------- P4: update ----------

    @Test
    void changingTeamsWithEntriesIs409AndEventUnchanged() {     // P4 guard: entries chose navi or vitality
        Event event = winterCup();
        when(eventRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(event));
        when(signupRepository.existsByPlayingInId(1L)).thenReturn(true);

        assertThatThrownBy(() -> service.update(1L, request("faze", "vitality")))
                .isInstanceOf(ConflictException.class)
                .hasMessage("event 1 has entries, so its teams cannot change");
        assertThat(event.getTeamA()).isEqualTo("navi");
    }

    @Test
    void keepingTeamsWithEntriesUpdatesOtherFields() {          // P4: same teams, so entries are not asked about
        Event event = winterCup();
        when(eventRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(event));
        EventRequest bigger = new EventRequest("Winter Cup Finals", "CS1.6", 20, "navi", "vitality",
                START, START.plusHours(6));

        Event updated = service.update(1L, bigger);

        assertThat(updated.getName()).isEqualTo("Winter Cup Finals");
        assertThat(updated.getSpotsLeft()).isEqualTo(20);
        verifyNoInteractions(signupRepository);
        verify(eventRepository, never()).save(any());           // dirty checking writes it, no save() needed
    }

    // ---------- P2: filter ----------

    @Test
    void blankGameFilterIs400WithoutAQuery() {                  // P2: "?game=   "
        assertThatThrownBy(() -> service.list("   "))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("game filter must be 1 to 50 characters");
        verifyNoInteractions(eventRepository);
    }
}
