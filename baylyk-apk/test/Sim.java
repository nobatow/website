package tm.baylyk;

import java.util.ArrayDeque;
import java.util.Random;

/** Plays many games of bots only, on the JVM, to check that games end and nothing breaks. */
public class Sim {
    public static void main(String[] args) {
        int games = 2000, longest = 0, sum = 0, unfinished = 0;
        int[] wins = new int[Profession.ALL.length];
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
            });
            int n = 2 + g % 2;
            for (int i = 0; i < n; i++) game.players.add(new Player("Бот " + i, true, 0, Profession.ALL[rnd.nextInt(Profession.ALL.length)]));
            game.start();
            int steps = 0;
            while (!queue.isEmpty() && !game.finished && steps < 200000) {
                queue.poll().run();
                steps++;
            }
            if (!game.finished || game.round > 400) {
                unfinished++;
                continue;
            }
            for (int i = 0; i < Profession.ALL.length; i++) if (Profession.ALL[i] == game.winner.job) wins[i]++;
            sum += game.round;
            longest = Math.max(longest, game.round);
        }
        System.out.println("games " + games + ", unfinished " + unfinished + ", average rounds " + (sum / Math.max(1, games - unfinished)) + ", longest " + longest);
        for (int i = 0; i < wins.length; i++) System.out.println("  wins " + Profession.ALL[i].name + ": " + wins[i]);
    }
}
