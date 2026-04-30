package com.yourserver.hub.lobby;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Optional;

public final class LobbyAssignmentTelemetry {
    private final int capacity;
    private final Deque<LobbyAssignmentDiagnosticsSnapshot> assignments = new ArrayDeque<>();

    public LobbyAssignmentTelemetry(int capacity) {
        if (capacity < 1) {
            throw new IllegalArgumentException("capacity must be positive");
        }
        this.capacity = capacity;
    }

    public synchronized void record(LobbyAssignmentDiagnosticsSnapshot assignment) {
        assignments.addLast(assignment);
        while (assignments.size() > capacity) {
            assignments.removeFirst();
        }
    }

    public synchronized Optional<LobbyAssignmentDiagnosticsSnapshot> lastAssignment() {
        return Optional.ofNullable(assignments.peekLast());
    }

    public synchronized List<LobbyAssignmentDiagnosticsSnapshot> recentAssignments(int limit) {
        if (limit <= 0) {
            return List.of();
        }
        List<LobbyAssignmentDiagnosticsSnapshot> recent = new ArrayList<>();
        var iterator = assignments.descendingIterator();
        while (iterator.hasNext() && recent.size() < limit) {
            recent.add(iterator.next());
        }
        return List.copyOf(recent);
    }
}
