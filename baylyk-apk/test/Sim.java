package tm.baylyk;

import java.util.ArrayDeque;
import java.util.Random;

/** Plays many games of bots only, on the JVM, to check that games end and nothing breaks. */
public class Sim {
    public static void main(String[] args) {
        for (boolean real : new boolean[]{false, true}) {
            if (args.length > 0 && real != args[0].equals("real")) continue;
            Real.on = real;
            for (Region r : Region.ALL) {
                Region.current = r;
                System.out.println((real ? "REAL " : "") + r.name + ":");
                run();
            }
        }
    }

    static void run() {
        int games = Real.on ? 500 : 2000, longest = 0, sum = 0, unfinished = 0;
        int[] wins = new int[Region.current.jobs.length];
        for (int g = 0; g < games; g++) {
            final ArrayDeque<Runnable> queue = new ArrayDeque<Runnable>();
            final Random rnd = new Random(g);
            Game game = new Game(rnd, new Game.Listener() {
                public void log(String line) { }
                public void changed() { }
                public void later(Runnable r, long ms) { queue.add(r); }
                public void ask(Game.Ask a) { throw new IllegalStateException("a bot game asked a person"); }
                public void waitForRoll() { throw new IllegalStateException("no person here"); }
                public void over(Player winner) { }
                public void save() { }
            });
            int n = 1 + g % 3; // alone, with 1 or with 2 rivals
            for (int i = 0; i < n; i++) game.players.add(new Player("Бот " + i, true, 0, Region.current.jobs[rnd.nextInt(Region.current.jobs.length)]));
            game.start();
            int steps = 0;
            while (!queue.isEmpty() && !game.finished && steps < 2000000) {
                queue.poll().run();
                steps++;
            }
            if (!game.finished || game.round > 1000) {
                unfinished++;
                continue;
            }
            for (int i = 0; i < wins.length; i++) if (Region.current.jobs[i] == game.winner.job) wins[i]++;
            sum += game.round;
            longest = Math.max(longest, game.round);
        }
        System.out.println("games " + games + ", unfinished " + unfinished + ", average rounds " + (sum / Math.max(1, games - unfinished)) + ", longest " + longest);
        for (int i = 0; i < wins.length; i++) System.out.println("  wins " + Region.current.jobs[i].name + ": " + wins[i]);
    }
}
