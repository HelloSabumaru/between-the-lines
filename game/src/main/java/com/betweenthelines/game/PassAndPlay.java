package com.betweenthelines.game;

import java.util.Random;

import com.betweenthelines.game.Match.Action;
import com.betweenthelines.game.Match.Phase;
import com.betweenthelines.game.Match.Snapshot;

public final class PassAndPlay {
    private final Match match;
    private boolean clueVisible;

    public PassAndPlay(int playerCount, Random random) {
        if (playerCount < 2 || playerCount > Match.MAX_PLAYERS) {
            throw new IllegalArgumentException("Expected 2–6 players");
        }
        match = new Match("Player 1", random);
        for (int player = 2; player <= playerCount; player++) {
            match.addGuest("local-" + player, "Player " + player);
        }
        move(Action.START, null);
    }

    public Snapshot snapshot() {
        Snapshot state = match.snapshot(Match.HOST_ID);
        return switch (state.phase()) {
            case CLUE -> match.snapshot(clueVisible ? state.giverId() : state.guesserId());
            case GUESS -> match.snapshot(state.guesserId());
            default -> state;
        };
    }

    public void showClue() {
        if (match.snapshot(Match.HOST_ID).phase() == Phase.CLUE) clueVisible = true;
    }

    public boolean move(Action action, Integer position) {
        Snapshot view = snapshot();
        String actor = switch (action) {
            case CLUE_GIVEN -> clueVisible ? view.giverId() : null;
            case LOCK_GUESS -> view.guesserId();
            case NEXT, START -> Match.HOST_ID;
        };
        if (actor == null || !match.apply(actor, view.revision(), view.round(), action, position)) {
            return false;
        }
        clueVisible = false;
        return true;
    }
}
