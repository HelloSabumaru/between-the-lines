package com.betweenthelines.game;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

import com.betweenthelines.game.Prompts.Prompt;

public final class Match {
    public static final String HOST_ID = "host";
    public static final int MAX_PLAYERS = 6;
    public static final int MAX_NAME_LENGTH = 24;

    public enum Phase { LOBBY, CLUE, GUESS, REVEAL, RESULTS }
    public enum Action { START, CLUE_GIVEN, LOCK_GUESS, NEXT }
    public record Player(String id, String name) {}
    public record Snapshot(
            long revision, String viewerId, List<Player> players, Phase phase,
            int round, int totalRounds, int score, String giverId, String guesserId,
            Prompt prompt, Integer target, Integer guess, Integer points, String notice
    ) {}

    private final Random random;
    private final List<Player> players = new ArrayList<>();
    private List<Prompt> deck = Collections.emptyList();
    private Phase phase = Phase.LOBBY;
    private long revision = 0;
    private int round = 0;
    private int score = 0;
    private int target = 0;
    private Integer guess;
    private Integer points;
    private String notice;

    public Match(String hostName, Random random) {
        this.random = random;
        players.add(new Player(HOST_ID, cleanName(hostName)));
    }

    public static String cleanName(String name) {
        StringBuilder cleaned = new StringBuilder();
        name.codePoints()
                .filter(codePoint -> !Character.isISOControl(codePoint)
                        && Character.getType(codePoint) != Character.FORMAT
                        && Character.getType(codePoint) != Character.SURROGATE)
                .limit(MAX_NAME_LENGTH)
                .forEach(cleaned::appendCodePoint);
        return cleaned.toString().trim();
    }

    public boolean addGuest(String id, String name) {
        String nickname = cleanName(name);
        if (phase != Phase.LOBBY || players.size() >= MAX_PLAYERS || nickname.isEmpty()
                || id.isEmpty() || contains(id)) {
            return false;
        }
        players.add(new Player(id, nickname));
        revision++;
        return true;
    }

    public boolean contains(String id) {
        return players.stream().anyMatch(player -> player.id().equals(id));
    }

    public boolean removeGuest(String id) {
        if (HOST_ID.equals(id)) return false;
        int index = 0;
        while (index < players.size() && !players.get(index).id().equals(id)) index++;
        if (index == players.size()) return false;
        Player departed = players.remove(index);
        notice = departed.name() + " left the room.";
        if (phase != Phase.LOBBY && phase != Phase.RESULTS) {
            notice += " The match ended.";
            resetToLobby();
        }
        if (phase == Phase.RESULTS) resetToLobby();
        revision++;
        return true;
    }

    private void resetToLobby() {
        phase = Phase.LOBBY;
        deck = Collections.emptyList();
        round = 0;
        score = 0;
        guess = null;
        points = null;
    }

    public boolean apply(String actor, long expectedRevision, int expectedRound, Action action,
                         Integer value) {
        if (revision != expectedRevision || round != expectedRound) return false;
        switch (action) {
            case START -> {
                if (!HOST_ID.equals(actor) || players.size() < 2
                        || (phase != Phase.LOBBY && phase != Phase.RESULTS)) return false;
                deck = new ArrayList<>(Prompts.all());
                Collections.shuffle(deck, random);
                round = 1;
                score = 0;
                notice = null;
                prepareRound();
            }
            case CLUE_GIVEN -> {
                if (phase != Phase.CLUE || !giverId().equals(actor)) return false;
                phase = Phase.GUESS;
            }
            case LOCK_GUESS -> {
                if (phase != Phase.GUESS || !guesserId().equals(actor) || value == null
                        || value < 0 || value > 100) return false;
                guess = value;
                points = pointsForDistance(Math.abs(target - value));
                score += points;
                phase = Phase.REVEAL;
            }
            case NEXT -> {
                if (phase != Phase.REVEAL || !HOST_ID.equals(actor)) return false;
                if (round == totalRounds()) {
                    phase = Phase.RESULTS;
                } else {
                    round++;
                    prepareRound();
                }
            }
        }
        revision++;
        return true;
    }

    private void prepareRound() {
        target = random.nextInt(101);
        guess = null;
        points = null;
        phase = Phase.CLUE;
    }

    private int totalRounds() {
        return players.size() * 2;
    }

    private String giverId() {
        return players.get((round - 1) % players.size()).id();
    }

    private String guesserId() {
        return players.get(round % players.size()).id();
    }

    public Snapshot snapshot(String viewerId) {
        if (!contains(viewerId)) throw new IllegalArgumentException("Viewer is outside the room");
        var roster = Collections.unmodifiableList(new ArrayList<>(players));
        boolean active = phase == Phase.CLUE || phase == Phase.GUESS || phase == Phase.REVEAL;
        String giver = active ? giverId() : null;
        Integer visibleTarget = phase == Phase.REVEAL || (active && viewerId.equals(giver))
                ? target : null;
        return new Snapshot(revision, viewerId, roster, phase, round,
                phase == Phase.LOBBY ? 0 : totalRounds(), score, giver,
                active ? guesserId() : null, active ? deck.get(round - 1) : null,
                visibleTarget, phase == Phase.REVEAL ? guess : null,
                phase == Phase.REVEAL ? points : null, notice);
    }

    public static int pointsForDistance(int distance) {
        if (distance <= 5) return 3;
        if (distance <= 12) return 2;
        if (distance <= 20) return 1;
        return 0;
    }
}
