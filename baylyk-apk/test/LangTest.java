package tm.baylyk;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;

/** Plays games of a person who taps at random in every country and mode, and looks for Russian left in the Turkmen texts. */
public class LangTest {
    static final Map<String, String> LEFT = new TreeMap<String, String>();
    static final java.util.Set<String> SHOWN = new java.util.TreeSet<String>();

    static void see(String s) {
        String t = L.t(s);
        if (SHOWN.size() < 20000) SHOWN.add(t);
        if (t.matches("(?s).*[А-Яа-яЁё{}].*")) LEFT.put(s.replaceAll("[0-9][0-9.,\u00a0]*", "9"), s + "\n      -> " + t);
    }

    public static void main(String[] args) {
        L.tk = true;
        for (int i = 0; i + 1 < Tk.PAIRS.length; i += 2) {
            if (Tk.PAIRS[i + 1].matches("(?s).*[А-Яа-яЁё].*")) throw new IllegalStateException("Russian in Turkmen: " + Tk.PAIRS[i + 1]);
            int holes = Tk.PAIRS[i].replaceAll("[^#*]", "").length();
            for (int h = 1; h <= 9; h++) if (Tk.PAIRS[i + 1].contains("{" + h + "}") != (h <= holes)) throw new IllegalStateException("holes of: " + Tk.PAIRS[i]);
        }
        long until = System.currentTimeMillis() + 25000;
        int games = 0;
        for (int g = 0; System.currentTimeMillis() < until; g++, games++) {
            Region.current = Region.ALL[g % 4];
            Real.on = g % 8 >= 4;
            final ArrayDeque<Runnable> queue = new ArrayDeque<Runnable>();
            final Random taps = new Random(g);
            final Game[] box = new Game[1];
            Game game = new Game(new Random(g + 7), new Game.Listener() {
                public void log(String line) { see(line); }
                public void changed() { }
                public void later(Runnable r, long ms) { queue.add(r); }
                public void ask(final Game.Ask a) {
                    see(a.title);
                    see(a.message);
                    for (String o : a.options) see(o);
                    if (a.say != null) for (int k : new int[]{0, 1, 40, 100000}) see(a.say.say(k));
                    for (String[] r : a.rows) { see(r[1]); see(r[2]); }
                    queue.add(new Runnable() { public void run() { a.answer.done(taps.nextInt(a.options.length), a.number ? taps.nextInt(Math.min(a.max, 500) + 1) : 0); } });
                }
                public void waitForRoll() {
                    Player p = box[0].human();
                    if (taps.nextInt(30) == 0) p.cash += Region.current.amount(300000);
                    if (taps.nextInt(6) == 0) box[0].takeLoan(p, 1 + taps.nextInt(Game.loanStep() * 5));
                    if (taps.nextInt(6) == 0) box[0].repayLoan(p, taps.nextBoolean() ? p.loan : Game.loanStep());
                    if (taps.nextInt(9) == 0) box[0].payDebt(p, taps.nextInt(3), 1 + p.cash / 3);
                    if (taps.nextInt(9) == 0) box[0].openDeposit(p, Region.current.deposits[taps.nextInt(Region.current.deposits.length)], p.cash / 2);
                    if (!p.deposits.isEmpty() && taps.nextInt(20) == 0) box[0].closeDeposit(p, p.deposits.get(0));
                    if (!p.assets.isEmpty() && taps.nextInt(9) == 0) box[0].payAsset(p, p.assets.get(0), 1 + p.cash / 2);
                    for (String s : p.spent) see(s);
                    for (Asset a : p.assets) see(a.name);
                    see(Model.period(p.months));
                    queue.add(new Runnable() { public void run() { box[0].roll(); } });
                }
                public void over(Player winner) { if (!box[0].extended) box[0].extend(taps.nextBoolean() ? 5 : 0, 10); }
                public void save() { }
            });
            box[0] = game;
            game.players.add(new Player("Вы", false, 0, Region.current.jobs[g % 6]));
            game.players.add(new Player("Азат (бот)", true, 0, Region.current.jobs[(g + 1) % 6]));
            game.start();
            for (int steps = 0; !queue.isEmpty() && !(game.finished && game.extended) && steps < 15000; steps++) queue.poll().run();
        }
        for (Region r : Region.ALL) {
            see(r.name); see(r.cardName); see(r.intro);
            for (Profession j : r.jobs) see(j.name);
            for (DepositKind k : r.deposits) see(k.name + ", " + Real.percent(k.rate) + ": +" + 100 + " / мес");
        }
        for (String s : LEFT.values()) System.out.println("RUSSIAN LEFT: " + s);
        System.out.println(games + " games, " + SHOWN.size() + " different texts, with Russian left: " + LEFT.size());
        if (args.length > 0) for (String s : SHOWN) System.out.println(s);
    }
}
