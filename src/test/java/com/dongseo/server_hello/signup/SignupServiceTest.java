package com.dongseo.server_hello.signup;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.dongseo.server_hello.account.AppUser;
import com.dongseo.server_hello.account.AppUserRepository;
import com.dongseo.server_hello.error.BadRequestException;
import com.dongseo.server_hello.error.ConflictException;
import com.dongseo.server_hello.error.ForbiddenException;
import com.dongseo.server_hello.error.NotFoundException;
import com.dongseo.server_hello.event.Event;
import com.dongseo.server_hello.event.EventRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDateTime;
import java.util.Optional;

// SignupService alone (rules A, B and C): no Spring, no database. The repositories are Mockito fakes,
// so each test sets up exactly the rows it needs and checks what the service saved, changed or refused
@ExtendWith(MockitoExtension.class)
class SignupServiceTest {

    @Mock SignupRepository signupRepository;
    @Mock EventRepository eventRepository;
    @Mock AppUserRepository appUserRepository;
    @InjectMocks SignupService service;         // new SignupService(signupRepository, eventRepository, appUserRepository)

    private static final LocalDateTime START = LocalDateTime.of(2027, 1, 10, 18, 0);
    private final AppUser loop  = new AppUser("loop", "hash", "USER");
    private final AppUser back  = new AppUser("back", "hash", "USER");

    // ids are normally set by the database; ReflectionTestUtils sets the private field instead
    private static Event event(long id, int spotsLeft, String teamA, String teamB) {
        Event event = new Event("Winter Cup", "CS1.6", spotsLeft, teamA, teamB, START, START.plusHours(4));
        ReflectionTestUtils.setField(event, "id", id);
        return event;
    }

    private static Signup signup(long id, Event event, AppUser owner, String association) {
        Signup signup = new Signup(event, owner, association);
        ReflectionTestUtils.setField(signup, "id", id);
        return signup;
    }

    // ---------- C1: create (rules A and B) ----------

    @Test
    void createStoresTheLoggedInOwnerAndTakesASpot() {          // C1 success
        Event winterCup = event(1, 8, "navi", "vitality");
        when(appUserRepository.findByUsername("loop")).thenReturn(Optional.of(loop));
        when(eventRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(winterCup));
        when(signupRepository.save(any(Signup.class))).thenAnswer(call -> call.getArgument(0));

        service.create(1L, "loop", "NAVI");

        ArgumentCaptor<Signup> saved = ArgumentCaptor.forClass(Signup.class);
        verify(signupRepository).save(saved.capture());
        assertThat(saved.getValue().getOwner()).isSameAs(loop);         // the token's user, not the body
        assertThat(saved.getValue().getPlayingIn()).isSameAs(winterCup);
        assertThat(saved.getValue().getAssociation()).isEqualTo("navi"); // stored as the event spells it
        assertThat(winterCup.getSpotsLeft()).isEqualTo(7);              // one spot taken
    }

    @Test
    void fullEventIs409AndNothingSaved() {                      // rule A (R7 #1)
        Event duelNight = event(2, 0, null, null);
        when(appUserRepository.findByUsername("loop")).thenReturn(Optional.of(loop));
        when(eventRepository.findByIdForUpdate(2L)).thenReturn(Optional.of(duelNight));

        assertThatThrownBy(() -> service.create(2L, "loop", null))
                .isInstanceOf(ConflictException.class)
                .hasMessage("no more spots left in the tournament");
        verify(signupRepository, never()).save(any());
        assertThat(duelNight.getSpotsLeft()).isZero();                  // not pushed below 0
    }

    @Test
    void wrongTeamIs400AndNoSpotTaken() {                       // rule B (R7 #2)
        Event winterCup = event(1, 8, "navi", "vitality");
        when(appUserRepository.findByUsername("loop")).thenReturn(Optional.of(loop));
        when(eventRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(winterCup));

        assertThatThrownBy(() -> service.create(1L, "loop", "faze"))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("entry must match either team listed in the event");
        verify(signupRepository, never()).save(any());
        assertThat(winterCup.getSpotsLeft()).isEqualTo(8);
    }

    @Test
    void enteringTheSameEventTwiceIs409AndNothingSaved() {      // one entry per event, whichever team
        Event winterCup = event(1, 8, "navi", "vitality");
        when(appUserRepository.findByUsername("loop")).thenReturn(Optional.of(loop));
        when(eventRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(winterCup));
        when(signupRepository.existsByPlayingInIdAndOwnerUsername(1L, "loop")).thenReturn(true);

        assertThatThrownBy(() -> service.create(1L, "loop", "vitality"))
                .isInstanceOf(ConflictException.class)
                .hasMessage("you already have an entry in event 1");
        verify(signupRepository, never()).save(any());
        assertThat(winterCup.getSpotsLeft()).isEqualTo(8);
    }

    @Test
    void teamForAnEventWithoutTeamsIs400() {                    // rule B, other side: Aim Arena has no teams
        Event aimArena = event(3, 30, null, null);
        when(appUserRepository.findByUsername("loop")).thenReturn(Optional.of(loop));
        when(eventRepository.findByIdForUpdate(3L)).thenReturn(Optional.of(aimArena));

        assertThatThrownBy(() -> service.create(3L, "loop", "navi"))
                .isInstanceOf(BadRequestException.class);
        verify(signupRepository, never()).save(any());
    }

    // ---------- C4 / C5: find and update (rule C) ----------

    @Test
    void readingAnotherUsersEntryIs403ButAdminMayRead() {       // C4, rule C (R7 #3 is the C5 version)
        Signup loops = signup(1, event(1, 8, "navi", "vitality"), loop, "navi");
        when(signupRepository.findByIdWithEventAndOwner(1L)).thenReturn(Optional.of(loops));

        assertThatThrownBy(() -> service.find(1L, "back", false))
                .isInstanceOf(ForbiddenException.class)
                .hasMessage("entry 1 belongs to another user");
        assertThat(service.find(1L, "admin", true)).isSameAs(loops);
    }

    @Test
    void changingAnotherUsersTeamIs403AndNothingChanges() {     // C5, rule C
        Signup loops = signup(1, event(1, 8, "navi", "vitality"), loop, "navi");
        when(signupRepository.findByIdWithEventAndOwner(1L)).thenReturn(Optional.of(loops));

        assertThatThrownBy(() -> service.update(1L, "back", "vitality"))
                .isInstanceOf(ForbiddenException.class)
                .hasMessage("entry 1 belongs to another user");
        assertThat(loops.getAssociation()).isEqualTo("navi");
    }

    @Test
    void adminCannotChangeSomeoneElsesTeam() {                  // C5 is owner only: update() takes no admin flag
        Signup loops = signup(1, event(1, 8, "navi", "vitality"), loop, "navi");
        when(signupRepository.findByIdWithEventAndOwner(1L)).thenReturn(Optional.of(loops));

        assertThatThrownBy(() -> service.update(1L, "admin", "vitality"))
                .isInstanceOf(ForbiddenException.class);
        assertThat(loops.getAssociation()).isEqualTo("navi");
    }

    @Test
    void ownerChangesTeam() {                                   // C5 success
        Signup loops = signup(1, event(1, 8, "navi", "vitality"), loop, "navi");
        when(signupRepository.findByIdWithEventAndOwner(1L)).thenReturn(Optional.of(loops));

        service.update(1L, "loop", "Vitality");

        assertThat(loops.getAssociation()).isEqualTo("vitality");
    }

    // ---------- C6: delete ----------

    @Test
    void adminDeletingAnEntryFreesTheSpot() {                   // C6 success, admin on back's entry
        Signup backs = signup(4, event(1, 8, "navi", "vitality"), back, "vitality");
        when(signupRepository.findByIdWithEventAndOwner(4L)).thenReturn(Optional.of(backs));
        when(signupRepository.deleteSignup(4L)).thenReturn(1);

        service.delete(4L, "admin", true);

        verify(signupRepository).deleteSignup(4L);
        verify(eventRepository).freeSpot(1L);                   // the spot goes back to event 1
    }

    @Test
    void deletingAnotherUsersEntryIs403AndNothingDeleted() {    // C6, rule C
        Signup backs = signup(4, event(1, 8, "navi", "vitality"), back, "vitality");
        when(signupRepository.findByIdWithEventAndOwner(4L)).thenReturn(Optional.of(backs));

        assertThatThrownBy(() -> service.delete(4L, "loop", false))
                .isInstanceOf(ForbiddenException.class);
        verify(signupRepository, never()).deleteSignup(anyLong());
        verify(eventRepository, never()).freeSpot(anyLong());
    }

    @Test
    void entryDeletedByAnotherRequestIs404AndNoSpotFreed() {    // C6 race: two deletes at once, the second finds 0 rows
        Signup backs = signup(4, event(1, 8, "navi", "vitality"), back, "vitality");
        when(signupRepository.findByIdWithEventAndOwner(4L)).thenReturn(Optional.of(backs));
        when(signupRepository.deleteSignup(4L)).thenReturn(0);

        assertThatThrownBy(() -> service.delete(4L, "back", false))
                .isInstanceOf(NotFoundException.class)
                .hasMessage("entry 4 not found");
        verify(eventRepository, never()).freeSpot(anyLong());  // the spot is given back only once
    }
}
