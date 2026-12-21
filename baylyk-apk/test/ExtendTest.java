package tm.baylyk;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Real-mode games of a person who always buys, then goes on after the win: once for the x5 goal, once for 10 years. */
public class ExtendTest {
    public static void main(String[] args) {
        Real.on = true;
        int done5 = 0, doneYears = 0, games = 200, rounds5 = 0;
        for (int g = 0; g < games; g++) {
            Region.current = Region.ALL[g % Region.ALL.length];
            final ArrayDeque<Runnable> queue = new ArrayDeque<Runnable>();
            final int mode = g % 2; // 0: the x5 goal, 1: ten more years
            final Game[] box = new Game[1];
            final List<String> ends = new ArrayList<String>();
            Game game = new Game(new Random(g), new Game.Listener() {
                public void log(String line) { }
                public void changed() { }
                public void later(Runnable r, long ms) { queue.add(r); }
                public void ask(final Game.Ask a) { queue.add(new Runnable() { public void run() { a.answer.done(0, a.max); } }); }
                public void waitForRoll() { queue.add(new Runnable() { public void run() { box[0].roll(); } }); }
                public void over(Player winner) {
                    ends.add(winner == null ? "time" : "win");
                    if (!box[0].extended) box[0].extend(mode == 0 ? 5 : 0, mode == 0 ? 0 : 10);
                }
                public void save() { Save.read(Save.write(box[0], new ArrayList<String>()), new Random(), this, new ArrayList<String>()); }
            });
            box[0] = game;
            Random rnd = new Random(g);
            game.players.add(new Player("Вы", false, 0, Region.current.jobs[rnd.nextInt(Region.current.jobs.length)]));
            game.players.add(new Player("Бот", true, 1, Region.current.jobs[rnd.nextInt(Region.current.jobs.length)]));
            game.start();
            int steps = 0;
            while (!queue.isEmpty() && steps < 3000000) { queue.poll().run(); steps++; }
            if (ends.size() == 2 && game.finished) {
                if (mode == 0 && ends.get(1).equals("win")) { done5++; rounds5 += game.round; }
                if (mode == 1 && ends.get(1).equals("time")) doneYears++;
            } else if (mode == 1) {
                System.out.println("game " + g + ": ends " + ends + ", finished " + game.finished + ", months " + game.human().months + ", end at " + game.endMonth + ", steps " + steps);
            }
        }
        System.out.println("x5 goal reached after going on: " + done5 + " of " + games / 2 + " (average round " + rounds5 / Math.max(1, done5) + "); ten years ran out: " + doneYears + " of " + games / 2);
    }
}
