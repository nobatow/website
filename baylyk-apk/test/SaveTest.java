package tm.baylyk;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Saves bot games at each turn start, reads them back and checks that the read game writes the same text. */
public class SaveTest {
    public static void main(String[] args) {
        int checked = 0;
        for (int g = 0; g < 200; g++) {
            final int g2 = g;
            Region.current = Region.ALL[g % Region.ALL.length];
            Real.on = g % 8 >= 4;
            final ArrayDeque<Runnable> queue = new ArrayDeque<Runnable>();
            final List<String> log = new ArrayList<String>();
            final Game[] box = new Game[1];
            final int[] count = new int[1];
            Game.Listener ui = new Game.Listener() {
                public void log(String line) { log.add(line); }
                public void changed() { }
                public void later(Runnable r, long ms) { queue.add(r); }
                public void ask(Game.Ask a) { throw new IllegalStateException(); }
                public void waitForRoll() { throw new IllegalStateException(); }
                public void over(Player winner) { }
                public void save() {
                    String text = Save.write(box[0], Save.lastLines(log, 40));
                    Region before = Region.current;
                    Game read = Save.read(text, new Random(1), this, new ArrayList<String>());
                    if (read == null) throw new IllegalStateException("could not read:\n" + text);
                    String again = Save.write(read, Save.lastLines(log, 40));
                    if (!again.equals(text) || Region.current != before || Real.on != (g2 % 8 >= 4)) throw new IllegalStateException("differs:\n" + text + "\n---\n" + again);
                    count[0]++;
                }
            };
            Random rnd = new Random(g);
            box[0] = new Game(rnd, ui);
            int n = 2 + g % 2;
            for (int i = 0; i < n; i++) box[0].players.add(new Player("Бот " + i, true, i, i == 0 && g % 3 == 0
                    ? OwnJob.make(Region.current, "Своя " + g, 1 + rnd.nextInt(Region.current.jobs[5].salary * 2))
                    : Region.current.jobs[rnd.nextInt(Region.current.jobs.length)]));
            box[0].start();
            int steps = 0;
            while (!queue.isEmpty() && !box[0].finished && steps < 200000) { queue.poll().run(); steps++; }
            checked += count[0];
        }
        if (Save.read("garbage", new Random(), null, new ArrayList<String>()) != null) throw new IllegalStateException("garbage read");
        if (Save.read(Save.VERSION + "\nregion\t0\nplayer\tx", new Random(), null, new ArrayList<String>()) != null) throw new IllegalStateException("broken read");
        System.out.println("saves written, read and compared: " + checked);
    }
}
