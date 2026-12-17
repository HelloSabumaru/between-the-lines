package com.betweenthelines.game;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;

import com.betweenthelines.game.Match.Action;
import com.betweenthelines.game.Match.Phase;
import com.betweenthelines.game.Match.Snapshot;

public final class GameChecks {
    public static void main(String[] args) {
        scoring();
        deck();
        for (int players = 2; players <= Match.MAX_PLAYERS; players++) {
            fullMatch(players);
            passAndPlay(players);
        }
        departures();
        admission();
        System.out.println("Game checks passed for all supported group sizes.");
    }

    private static void passAndPlay(int size) {
        var game = new PassAndPlay(size, new Random(size));
        for (int round = 1; round <= size * 2; round++) {
            Snapshot handoff = game.snapshot();
            check(handoff.phase() == Phase.CLUE && handoff.round() == round, "Start with a clue handoff");
            check(handoff.target() == null, "Handoff hides target");
            check(!game.move(Action.CLUE_GIVEN, null), "Handoff must come before clue");
            game.showClue();
            Snapshot clue = game.snapshot();
            check(clue.viewerId().equals(clue.giverId()) && clue.target() != null, "Reveal to the clue giver");
            check(game.move(Action.CLUE_GIVEN, null), "Hide target and pass to guesser");
            game.showClue();
            Snapshot guess = game.snapshot();
            check(guess.viewerId().equals(guess.guesserId()) && guess.target() == null,
                    "The guesser cannot reopen the secret");
            check(game.move(Action.LOCK_GUESS, clue.target()), "Guesser can lock a guess");
            Snapshot reveal = game.snapshot();
            check(reveal.score() == round * 3 && clue.target().equals(reveal.target()), "Reveal and score");
            check(game.move(Action.NEXT, null), "Group can advance");
        }
        check(game.snapshot().phase() == Phase.RESULTS, "One-phone results");
        check(game.move(Action.START, null), "One-phone rematch");
        check(game.snapshot().round() == 1 && game.snapshot().target() == null, "Rematch hides first target");
    }

    private static void scoring() {
        int[][] cases = {{0, 3}, {5, 3}, {6, 2}, {12, 2}, {13, 1}, {20, 1}, {21, 0}, {100, 0}};
        for (int[] pair : cases) {
            check(Match.pointsForDistance(pair[0]) == pair[1], "Score at distance " + pair[0]);
        }
    }

    private static void deck() {
        var prompts = Prompts.all();
        check(prompts.size() == 60, "There should be 60 prompts");
        check(new HashSet<>(prompts).size() == prompts.size(), "All prompts should be unique");
        for (var prompt : prompts) {
            check(!prompt.left().isBlank() && !prompt.right().isBlank(), "Both endpoints are required");
        }
    }

    private static void fullMatch(int size) {
        Match match = new Match("Host", new Random(size));
        var ids = new ArrayList<>(List.of(Match.HOST_ID));
        for (int index = 1; index < size; index++) {
            String id = "guest" + index;
            check(match.addGuest(id, "Player " + index), "Add " + id);
            ids.add(id);
        }

        check(!action(match, ids.get(1), Action.START, null), "Guest cannot start");
        check(action(match, Match.HOST_ID, Action.START, null), "Host starts");
        check(!match.addGuest("late", "Late"), "Cannot join an active match");
        var seen = new HashSet<Prompts.Prompt>();
        for (int round = 1; round <= size * 2; round++) {
            String giver = ids.get((round - 1) % size);
            String guesser = ids.get(round % size);
            Snapshot clue = match.snapshot(giver);
            check(clue.phase() == Phase.CLUE && clue.round() == round, "Clue phase for correct round");
            check(clue.giverId().equals(giver) && clue.guesserId().equals(guesser), "Rotate both roles");
            check(clue.totalRounds() == size * 2, "Two turns per player");
            check(seen.add(clue.prompt()), "No repeated prompt within match");
            check(clue.target() != null && clue.target() >= 0 && clue.target() <= 100, "Valid secret");
            check(!action(match, guesser, Action.CLUE_GIVEN, null), "Only clue giver advances to guessing");
            check(!action(match, guesser, Action.LOCK_GUESS, 50), "Guess disabled before clue");
            verifyVisibility(match, ids, giver);
            check(action(match, giver, Action.CLUE_GIVEN, null), "Clue submitted");
            verifyVisibility(match, ids, giver);
            check(!action(match, giver, Action.LOCK_GUESS, 50), "Only the guesser can lock a guess");
            check(!action(match, guesser, Action.LOCK_GUESS, -1), "Reject out-of-range position");
            check(!action(match, guesser, Action.LOCK_GUESS, 101), "Reject out-of-range position");
            check(!action(match, guesser, Action.LOCK_GUESS, null), "Reject missing position");
            Snapshot current = match.snapshot(guesser);
            check(!match.apply(guesser, current.revision(), round + 1, Action.LOCK_GUESS, 50), "Reject wrong round");
            check(action(match, guesser, Action.LOCK_GUESS, clue.target()), "Lock guess");
            check(!match.apply(guesser, current.revision(), round, Action.LOCK_GUESS, clue.target()), "Reject stale duplicate");
            check(!action(match, guesser, Action.LOCK_GUESS, clue.target()), "Reject duplicate at new revision");
            for (String id : ids) {
                Snapshot reveal = match.snapshot(id);
                check(reveal.phase() == Phase.REVEAL, "Reveal to all");
                check(clue.target().equals(reveal.target()) && clue.target().equals(reveal.guess()), "Reveal target and guess");
                check(reveal.points() == 3 && reveal.score() == round * 3, "Perfect guess scored once");
            }
            check(!action(match, ids.get(1), Action.NEXT, null), "Only host advances after reveal");
            check(action(match, Match.HOST_ID, Action.NEXT, null), "Host advances");
        }
        Snapshot results = match.snapshot(Match.HOST_ID);
        check(results.phase() == Phase.RESULTS && results.score() == size * 6, "Final score");
        check(results.target() == null && results.prompt() == null, "Results omit round details");
        check(!action(match, ids.get(1), Action.START, null), "Only host rematches");
        check(action(match, Match.HOST_ID, Action.START, null), "Start rematch");
        Snapshot rematch = match.snapshot(Match.HOST_ID);
        check(rematch.round() == 1 && rematch.score() == 0, "Rematch resets round and score");
        check(rematch.revision() > results.revision() && rematch.players().equals(results.players()),
                "Rematch keeps roster and advances revision");
    }

    private static void verifyVisibility(Match match, List<String> ids, String giver) {
        for (String id : ids) {
            Snapshot view = match.snapshot(id);
            check((view.target() != null) == id.equals(giver), "Only clue giver sees target before reveal");
            check(view.guess() == null && view.points() == null, "Unrevealed view has no result");
        }
    }

    private static void departures() {
        Match match = new Match("Host", new Random(2));
        match.addGuest("a", "Ada");
        match.addGuest("b", "Bec");
        check(action(match, Match.HOST_ID, Action.START, null), "Start before departure");
        check(!match.removeGuest(Match.HOST_ID), "Host is not a guest");
        check(match.removeGuest("a"), "Remove a guest");
        Snapshot remaining = match.snapshot("b");
        check(remaining.phase() == Phase.LOBBY && remaining.round() == 0, "Return to lobby");
        check(remaining.players().size() == 2 && remaining.target() == null, "Remove guest and secret");
        check(remaining.notice().contains("Ada") && remaining.notice().contains("match ended"), "Describe departure");
        check(action(match, Match.HOST_ID, Action.START, null), "Restart with remaining players");
        check(!match.removeGuest("a"), "Do not remove the same guest twice");
    }

    private static void admission() {
        Match match = new Match("Host", new Random(2));
        check(!action(match, Match.HOST_ID, Action.START, null), "Cannot start alone");
        check(!match.addGuest("empty", " \n "), "Reject blank nicknames");
        check(!match.addGuest(Match.HOST_ID, "Other host"), "Reject duplicate ID");
        check(!match.addGuest("", "No ID"), "Reject empty ID");
        for (int index = 1; index < Match.MAX_PLAYERS; index++) {
            check(match.addGuest("guest" + index, " Player " + index), "Admit to capacity");
        }
        check(!match.addGuest("overflow", "Overflow"), "Reject above capacity");
        check(Match.cleanName("  🎉Ada\u202E ").equals("🎉Ada"), "Clean control and format characters");
        check(Match.cleanName("🎉".repeat(25)).equals("🎉".repeat(24)), "Truncate by code point");
    }

    private static boolean action(Match match, String actor, Action action, Integer value) {
        Snapshot view = match.snapshot(actor);
        return match.apply(actor, view.revision(), view.round(), action, value);
    }

    private static void check(boolean passed, String requirement) {
        if (!passed) throw new AssertionError(requirement);
    }
}
