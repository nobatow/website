package tm.baylyk;

import java.util.ArrayDeque;
import java.util.Random;

/** Games with 1 "person" who taps random buttons, to run every dialog path of the rules. */
public class HumanSim {
    static final java.util.List<String> LOG = new java.util.ArrayList<String>();
    public static void main(String[] args) {
        int games = 500, asks = 0, finished = 0;
        for (int g = 0; g < games; g++) {
            Region.current = Region.ALL[g % Region.ALL.length];
            Real.on = g % 8 >= 4;
            final ArrayDeque<Runnable> queue = new ArrayDeque<Runnable>();
            final Random rnd = new Random(1000 + g), taps = new Random(g);
            final Game[] box = new Game[1];
            final int[] count = new int[1];
            Game game = new Game(rnd, new Game.Listener() {
                public void log(String line) { LOG.add(line); if (LOG.size() > 12) LOG.remove(0); }
                public void changed() { box[0].human().expenses(); }
                public void later(Runnable r, long ms) { queue.add(r); }
                public void ask(final Game.Ask a) {
                    count[0]++;
                    if (a.options == null || a.options.length == 0 || a.message == null) throw new IllegalStateException("empty ask");
                    queue.add(new Runnable() { public void run() { a.answer.done(taps.nextInt(a.options.length), a.number ? taps.nextInt(a.max + 1) : 0); } });
                }
                public void waitForRoll() {
                    Player p = box[0].human();
                    if (taps.nextInt(4) == 0) box[0].takeLoan(p, 1 + taps.nextInt(Game.loanStep() * 5));
                    if (taps.nextInt(3) == 0) box[0].repayLoan(p, taps.nextBoolean() ? p.loan : Game.loanStep());
                    box[0].payOff(p, taps.nextInt(3));
                    if (Region.current.deposits.length > 0 && taps.nextInt(4) == 0) box[0].openDeposit(p, Region.current.deposits[taps.nextInt(Region.current.deposits.length)], taps.nextInt(p.cash + 1));
                    if (!p.deposits.isEmpty() && taps.nextInt(6) == 0) box[0].closeDeposit(p, p.deposits.get(taps.nextInt(p.deposits.size())));
                    if (!p.assets.isEmpty() && taps.nextInt(4) == 0) box[0].payAsset(p, p.assets.get(taps.nextInt(p.assets.size())), taps.nextInt(p.cash + 1));
                    if (taps.nextInt(3) == 0) box[0].payDebt(p, taps.nextInt(3), taps.nextInt(Math.max(1, p.cash + 1)));
                    queue.add(new Runnable() { public void run() { box[0].roll(); } });
                }
                public void over(Player winner) { }
                public void save() { }
            });
            box[0] = game;
            game.players.add(new Player("Вы", false, 0, Region.current.jobs[g % Region.current.jobs.length]));
            if (g % 3 != 0) game.players.add(new Player("Бот", true, 0, Region.current.jobs[rnd.nextInt(Region.current.jobs.length)]));
            if (g % 2 == 0) game.players.add(new Player("Бот 2", true, 0, Region.current.jobs[rnd.nextInt(Region.current.jobs.length)]));
            game.start();
            int steps = 0;
            while (!queue.isEmpty() && !game.finished && steps < 300000) {
                queue.poll().run(); steps++;
                for (Player p : game.players) if (p.cash < 0) { for (String l : LOG) System.out.println(l); throw new IllegalStateException(p.name + " negative cash " + p.cash + " loan " + p.loan); }
            }
            if (game.finished) finished++;
            asks += count[0];
            for (Player p : game.players) if (p.cash < 0) throw new IllegalStateException("negative cash " + p.cash);
        }
        System.out.println("games " + games + ", finished " + finished + ", dialogs answered " + asks);
    }
}
