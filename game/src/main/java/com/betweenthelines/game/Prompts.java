package com.betweenthelines.game;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class Prompts {
    public record Prompt(String left, String right) {}

    private static final String DECK = """
            Worth waking up early for | Worth staying up late for
            Built for a rainy afternoon | Built for a sunny morning
            Belongs in a desk drawer | Belongs in a display case
            Order it for yourself | Order it for the whole table
            A good first impression | A good lasting memory
            Best viewed from far away | Best examined up close
            An excuse to stay in | A reason to go out
            Feels like a spare part | Feels like the main attraction
            Something to lend a friend | Something to give a friend
            Suitable for a picnic | Suitable for a formal dinner
            Improved by silence | Improved by a crowd
            Makes a good souvenir | Makes a good family heirloom
            Better on the way there | Better on the way home
            A one-trip errand | An all-afternoon expedition
            A reassuring sound | A sound that stops the conversation
            A reason to take the stairs | A reason to wait for the elevator
            Tastes better fresh | Tastes better the next day
            Looks better in motion | Looks better in a still photo
            Fits on a postcard | Deserves a whole documentary
            Easy to wrap | Nearly impossible to wrap
            A low-stakes dare | A lifelong story
            A skill for a camping trip | A skill for a dinner party
            An impulse purchase | Something you'd save up for
            Easy to describe out loud | Easier to draw than explain
            A reward for finishing | An incentive to get started
            Belongs on a fridge | Belongs on a billboard
            Exciting to unwrap | Satisfying to use every day
            Best at the beginning | Best at the very end
            A detail you'd overlook | The first thing you'd notice
            Feels borrowed from the past | Feels sent from the future
            A routine to keep | A routine to shake up
            Worth a two-minute detour | Worth changing the whole route
            A background character | A scene stealer
            A snack you pack just in case | A snack you build the day around
            Best left untouched | Asking to be customized
            Would make a good shop name | Would make a good band name
            An excellent hiding place | An excellent meeting point
            Ideal for doing alone | Ideal for doing with a group
            A good icebreaker | A good way to end the night
            Feels like a practical lesson | Feels like a magic trick
            Belongs in carry-on luggage | Belongs in checked baggage
            Most fun to plan | Most fun to improvise
            A tiny favor | A major rescue
            Good on the first try | Gets better with practice
            Invites a quick glance | Invites a long stare
            Feels like a shortcut | Feels like an extra step
            Looks right in miniature | Looks right at enormous scale
            Sounds easy on paper | Sounds easier after a demonstration
            A keepsake you carry | A keepsake you put on a shelf
            A recipe to follow closely | A recipe to make your own
            A place to people-watch | A place to clear your head
            A pleasure to organize | A pleasure to get messy
            Designed for a pocket | Designed for two hands
            Suits a handwritten note | Suits a loud announcement
            A good use of five minutes | A good use of a whole weekend
            Feels right in a cabin | Feels right on a rooftop
            A reason to open the window | A reason to shut the door
            A song for the kitchen | A song for the open road
            A gift for a curious kid | A gift for a curious grandparent
            Better as a small surprise | Better as a big reveal
            """;

    public static List<Prompt> all() {
        var prompts = new ArrayList<Prompt>();
        for (String line : DECK.split("\n")) {
            int divider = line.indexOf(" | ");
            prompts.add(new Prompt(line.substring(0, divider), line.substring(divider + 3)));
        }
        return Collections.unmodifiableList(prompts);
    }

    private Prompts() {}
}
