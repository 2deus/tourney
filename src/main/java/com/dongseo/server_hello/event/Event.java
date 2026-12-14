package com.dongseo.server_hello.event;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.LocalDateTime;

import static jakarta.persistence.GenerationType.IDENTITY;

// the parent: a tournament an admin manages. Players enter it by creating a Signup (the child)
@Entity
@Table(name = "event")
public class Event {
    @Id
    @GeneratedValue(strategy = IDENTITY)
    private Long          id;
    private String        name;
    private String        game;         // the title played, e.g. "CS2"; P2 filters on it
    private int           spotsLeft;    // free places; C1 takes one, C6 gives it back (rule A: 0 means full)
    // named by hand: Spring only adds "_" before a capital followed by a small letter, so teamA would map to "teama"
    @Column(name = "team_a")
    private String        teamA;        // both teams set, or both null for an event without teams (rule B)
    @Column(name = "team_b")
    private String        teamB;
    private LocalDateTime startTime;
    private LocalDateTime endTime;

    protected Event() {}  // for Hibernate: JPA creates entities through a no-argument constructor

    public Event(String name, String game, int spotsLeft, String teamA, String teamB,
                 LocalDateTime startTime, LocalDateTime endTime) {
        update(name, game, spotsLeft, teamA, teamB, startTime, endTime);
    }

    // P4 replaces every field; inside a transaction, Hibernate writes the change on commit (dirty checking)
    public void update(String name, String game, int spotsLeft, String teamA, String teamB,
                       LocalDateTime startTime, LocalDateTime endTime) {
        this.name      = name;
        this.game      = game;
        this.spotsLeft = spotsLeft;
        this.teamA     = teamA;
        this.teamB     = teamB;
        this.startTime = startTime;
        this.endTime   = endTime;
    }

    // C1: the service locks the row and checks rule A (spotsLeft > 0) before calling this;
    // the table's CHECK (spots_left >= 0) is the backstop. C6 gives a spot back with EventRepository.freeSpot
    public void takeSpot() { spotsLeft--; }

    public boolean hasTeams() { return teamA != null; }

    // rule B: which of this event's two teams does the association name? null if neither.
    // case is ignored ("NAVI" picks "navi"), like MySQL's own comparisons, and the event's spelling is returned
    public String teamMatching(String association) {
        if (association == null || teamA == null) return null;
        if (association.equalsIgnoreCase(teamA)) return teamA;
        if (association.equalsIgnoreCase(teamB)) return teamB;
        return null;
    }

    public Long          getId()        { return id; }
    public String        getName()      { return name; }
    public String        getGame()      { return game; }
    public int           getSpotsLeft() { return spotsLeft; }
    public String        getTeamA()     { return teamA; }
    public String        getTeamB()     { return teamB; }
    public LocalDateTime getStartTime() { return startTime; }
    public LocalDateTime getEndTime()   { return endTime; }
}
