package com.dongseo.server_hello.signup;

import com.dongseo.server_hello.account.AppUser;
import com.dongseo.server_hello.event.Event;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;

import static jakarta.persistence.FetchType.LAZY;
import static jakarta.persistence.GenerationType.IDENTITY;

// the child: one player's place in one event. Many sign-ups belong to one event (N:1)
// and many sign-ups belong to one account (N:1).
// the API keeps the proposal's URLs (/api/entry, /api/event/{id}/entry); in code and in the database it is a Signup
@Entity
@Table(name = "signup")
public class Signup {
    @Id
    @GeneratedValue(strategy = IDENTITY)
    private Long id;

    // LAZY: loading a sign-up does not load its event or owner until they are used.
    // the repository queries JOIN FETCH them where a response needs them, so there is no N+1
    @ManyToOne(fetch = LAZY, optional = false)
    @JoinColumn(name = "event_id")
    private Event playingIn;

    @ManyToOne(fetch = LAZY, optional = false)
    @JoinColumn(name = "owner_id")
    private AppUser owner;              // always the logged-in account, never taken from the request body

    private LocalDateTime createdAt;    // set by the server, never by the client
    private String association;         // the team played for; null in an event without teams (rule B)

    protected Signup() {}  // for Hibernate: JPA creates entities through a no-argument constructor

    public Signup(Event playingIn, AppUser owner, String association) {
        this.playingIn   = playingIn;
        this.owner       = owner;
        this.association = association;
        // whole seconds: the DATETIME column keeps no fractions (MySQL would round them),
        // so C1's response shows exactly what C3/C4 will read back later
        this.createdAt   = LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS);
    }

    // rule C: compares usernames, which come from the token's "sub" claim
    public boolean isOwnedBy(String username) {
        return owner.getUsername().equals(username);
    }

    // C5 changes only the association: the event (and so the spot taken) stays the same
    public void changeAssociation(String association) {
        this.association = association;
    }

    public Long          getId()          { return id; }
    public Event         getPlayingIn()   { return playingIn; }
    public AppUser       getOwner()       { return owner; }
    public LocalDateTime getCreatedAt()   { return createdAt; }
    public String        getAssociation() { return association; }
}
