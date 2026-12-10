package dev.orbitvisual.module;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;

/** Received combat events for one tracked player. Timestamps are monotonic milliseconds. */
final class CombatTrace {
    private static final long WINDOW = 10_000, MATCH = 220;
    private static final int CAPACITY = 256;
    private final ArrayDeque<Swing> swings = new ArrayDeque<>();
    private final ArrayDeque<Contact> hits = new ArrayDeque<>();
    private long observedSince, nextAlert = Long.MIN_VALUE;
    private float yaw, pitch, previousTurn, spinDegrees;
    private int spinSamples;
    private long lastRotation, spinStart, spinSeen;
    private boolean hasRotation, spun;
    private Vec3 snapDirection;
    private long snapAt;

    CombatTrace(long now) { observedSince = now; }

    void swing(long now) {
        prune(now);
        if (swings.size() >= CAPACITY) resetEvidence(now);
        var swing = new Swing(now);
        for (var it = hits.descendingIterator(); it.hasNext();) {
            Contact hit = it.next();
            if (now - hit.at > MATCH) break;
            if (!hit.paired) {
                hit.paired = swing.paired = true;
                break;
            }
        }
        swings.addLast(swing);
    }

    void hit(long now, Vec3 eye, AABB victim) {
        prune(now);
        // A sweep can damage several players in one server tick.
        if (!hits.isEmpty() && now - hits.getLast().at < 40) return;
        if (hits.size() >= CAPACITY) resetEvidence(now);
        var hit = new Contact(now, eye, victim);
        for (var it = swings.descendingIterator(); it.hasNext();) {
            Swing swing = it.next();
            if (now - swing.at > MATCH) break;
            if (!swing.paired) {
                hit.paired = swing.paired = true;
                break;
            }
        }
        hits.addLast(hit);
        checkAim(hit);
    }

    void rotation(long now, float newYaw, float newPitch) {
        if (!Float.isFinite(newYaw) || !Float.isFinite(newPitch)) return;
        float turn = Mth.wrapDegrees(newYaw - yaw);
        float tilt = Math.abs(newPitch - pitch);
        long gap = now - lastRotation;
        boolean continuous = hasRotation && gap > 0 && gap <= 175;
        if (continuous && (Math.abs(turn) >= 55 || tilt >= 40)) {
            snapDirection = Vec3.directionFromRotation(newPitch, newYaw);
            snapAt = now;
            if (!hits.isEmpty()) checkAim(hits.getLast());
        }
        boolean spinStep = continuous && gap >= 20 && Math.abs(turn) >= 25 && tilt <= 4;
        if (!spinStep || Math.signum(turn) != Math.signum(previousTurn)
                || Math.abs(turn - previousTurn) > 8 || now - spinStart > 2000) {
            spinStart = now;
            spinSamples = 0;
            spinDegrees = 0;
        }
        if (spinStep) {
            spinSamples++;
            spinDegrees += Math.abs(turn);
            if (spinSamples >= 10 && spinDegrees >= 1080 && now - spinStart >= 450) {
                spun = true;
                spinSeen = now;
            }
        }
        previousTurn = turn;
        lastRotation = now;
        yaw = newYaw;
        pitch = newPitch;
        hasRotation = true;
    }

    private void checkAim(Contact hit) {
        if (snapDirection == null || hit.snapped || Math.abs(hit.at - snapAt) > 150) return;
        if (!hit.box.contains(hit.eye) && hit.box.clip(hit.eye, hit.eye.add(snapDirection.scale(8))).isPresent()) {
            hit.snapped = true;
            snapDirection = null;
        }
    }

    String alert(long now, int minimumHits, int minimumSnaps, int cooldownSeconds) {
        prune(now);
        if (now < nextAlert) return null;
        long end = now - MATCH;
        int attempts = 0, paired = 0, snaps = 0;
        long first = end, last = end;
        for (Swing swing : swings) {
            if (swing.at > end) break;
            if (attempts == 0) first = swing.at;
            last = swing.at;
            attempts++;
            if (swing.paired) paired++;
        }
        for (Contact hit : hits) if (hit.snapped && hit.at <= end) snaps++;
        String reason;
        if (spun && now - spinSeen <= 500) reason = "Три быстрых оборота с почти постоянным шагом";
        else if (snaps >= minimumSnaps) reason = "Резких поворотов точно на цель при попадании за 10 с: " + snaps;
        else if (end - observedSince >= WINDOW && attempts >= minimumHits && attempts == paired && last - first >= 5000)
            reason = "Попаданий по игрокам за 10 с: " + paired + " из " + attempts + " наблюдаемых взмахов";
        else return null;
        nextAlert = now + cooldownSeconds * 1000L;
        return reason;
    }

    private void prune(long now) {
        long start = now - MATCH - WINDOW;
        while (!swings.isEmpty() && swings.getFirst().at < start) swings.removeFirst();
        while (!hits.isEmpty() && hits.getFirst().at < start) hits.removeFirst();
    }

    private void resetEvidence(long now) {
        swings.clear();
        hits.clear();
        observedSince = now;
        snapDirection = null;
    }

    private static final class Swing {
        final long at;
        boolean paired;
        Swing(long at) { this.at = at; }
    }

    private static final class Contact {
        final long at;
        final Vec3 eye;
        final AABB box;
        boolean paired, snapped;
        Contact(long at, Vec3 eye, AABB box) {
            this.at = at;
            this.eye = eye;
            this.box = box.inflate(.12);
        }
    }
}
