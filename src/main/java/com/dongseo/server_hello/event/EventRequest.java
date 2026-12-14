package com.dongseo.server_hello.event;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDateTime;

// P1 and P4 body. @Valid in the controller runs every check below; any failure is a 400
// with one fieldErrors entry per problem (ApiExceptionHandler.invalidFields)
public record EventRequest(
        @NotBlank(message = "name is required")
        @Size(max = 100, message = "name must be at most 100 characters")
        String name,

        @NotBlank(message = "game is required")
        @Size(max = 50, message = "game must be at most 50 characters")
        String game,

        // Integer, not int: a missing spotsLeft must be a 400, not a silent 0
        @NotNull(message = "spotsLeft is required")
        @Min(value = 0, message = "spotsLeft must be 0 or more")
        @Max(value = 1000, message = "spotsLeft must be 1000 or less")
        Integer spotsLeft,

        @Size(max = 50, message = "teamA must be at most 50 characters")
        String teamA,

        @Size(max = 50, message = "teamB must be at most 50 characters")
        String teamB,

        @NotNull(message = "startTime is required")
        LocalDateTime startTime,

        @NotNull(message = "endTime is required")
        LocalDateTime endTime
) {
    // runs when Jackson builds the record: "" or "  " for a team means "no team", stored as NULL.
    // otherwise "" would pass @Size here and then break the table's CHECK (a 409 for a client mistake)
    public EventRequest {
        teamA = blankToNull(teamA);
        teamB = blankToNull(teamB);
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.strip();
    }

    // checks that need two fields. Bean Validation treats an isX() method as a property "x",
    // so a false result shows up in fieldErrors under that name.
    // each returns true when a field it needs is missing: @NotNull already reports that once.
    // @JsonIgnore keeps them out of the JSON and out of Swagger's request schema

    @JsonIgnore
    @AssertTrue(message = "startTime must be before endTime")
    public boolean isTimeRangeValid() {
        return startTime == null || endTime == null || startTime.isBefore(endTime);
    }

    @JsonIgnore
    @AssertTrue(message = "teamA and teamB must both be set or both be empty")
    public boolean isTeamsComplete() {
        return (teamA == null) == (teamB == null);
    }

    // ignoring case, like MySQL's own comparison in the table's CHECK (team_a <> team_b)
    @JsonIgnore
    @AssertTrue(message = "teamA and teamB must be different")
    public boolean isTeamsDifferent() {
        return teamA == null || teamB == null || !teamA.equalsIgnoreCase(teamB);
    }
}
