package tm.baylyk;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * Writes a game to text and reads it back. A game is saved at the start of a turn, when nothing waits for anyone,
 * so a read game goes on with that turn. The decks are shuffled anew. One line per thing, fields split by tabs.
 */
final class Save {
    private Save() {
    }

    static final String VERSION = "baylyk 1";

    static String write(Game g, List<String> log) {
        StringBuilder b = new StringBuilder(VERSION).append('\n');
        if (Real.on) line(b, "mode", "real"); // before the region: the decks are made from both
        line(b, "region", indexOf(Region.current));
        line(b, "game", g.turn, g.round, g.lastDice, g.goal, g.endMonth, g.extended ? 1 : 0);
        for (Player p : g.players) {
            Profession j = p.job;
            if (jobIndex(j) < 0) line(b, "job", j.name, j.salary, j.tax, j.home, j.car, j.card, j.other, j.child, j.savings, j.homeDebt, j.carDebt, j.cardDebt);
            line(b, "player", p.name, p.bot ? 1 : 0, p.color, jobIndex(p.job), p.cash, p.children, p.loan, p.pos, p.skip, p.charity,
                    p.left[0] == 0 ? 1 : 0, p.left[1] == 0 ? 1 : 0, p.left[2] == 0 ? 1 : 0, p.raise, p.extra, p.months, p.left[0], p.left[1], p.left[2], p.target, p.stop, p.softUsed ? 1 : 0, p.term[0], p.term[1], p.term[2], p.loanLeft);
            for (Asset a : p.assets) line(b, "asset", a.name, a.kind, a.cost, a.down, a.mortgage, a.cf, a.net, a.rate, a.monthsLeft, a.grace);
            for (Deposit d : p.deposits) line(b, "deposit", kindIndex(d.kind), d.amount, d.months);
            for (String sp : p.spent) line(b, "spent", sp);
            for (Map.Entry<String, int[]> e : p.stocks.entrySet()) if (e.getValue()[0] > 0) line(b, "stock", e.getKey(), e.getValue()[0], e.getValue()[1]);
        }
        for (String l : log) line(b, "log", l);
        return b.toString();
    }

    /** The saved game, or null if the text is not a whole save of this version. The log lines go into log. */
    static Game read(String text, Random rnd, Game.Listener ui, List<String> log) {
        if (text == null || !text.startsWith(VERSION + "\n")) return null;
        try {
            String[] lines = text.split("\n");
            Game g = null;
            Player p = null;
            int[] head = null;
            Profession own = null; // a job of the person's own salary, given on the line before its player
            Real.on = false;
            for (int i = 1; i < lines.length; i++) {
                String[] f = lines[i].split("\t", -1);
                if (f[0].equals("job")) {
                    int[] v = new int[11];
                    for (int k = 0; k < 11; k++) v[k] = Integer.parseInt(f[k + 2]);
                    own = new Profession(f[1], v[0], v[1], v[2], v[3], v[4], v[5], v[6], v[7], v[8], v[9], v[10]);
                } else if (f[0].equals("mode")) {
                    Real.on = f[1].equals("real");
                } else if (f[0].equals("region")) {
                    Region.current = Region.ALL[Integer.parseInt(f[1])];
                    g = new Game(rnd, ui);
                } else if (f[0].equals("game")) {
                    head = new int[]{Integer.parseInt(f[1]), Integer.parseInt(f[2]), Integer.parseInt(f[3]), 1, 0, 0};
                    if (f.length > 6) for (int k = 0; k < 3; k++) head[3 + k] = Integer.parseInt(f[4 + k]);
                } else if (f[0].equals("player")) {
                    int ji = Integer.parseInt(f[4]);
                    p = new Player(f[1], f[2].equals("1"), Integer.parseInt(f[3]), ji < 0 ? own : Region.current.jobs[ji]);
                    if (p.job == null) return null;
                    own = null;
                    p.cash = Integer.parseInt(f[5]);
                    p.children = Integer.parseInt(f[6]);
                    p.loan = Integer.parseInt(f[7]);
                    p.pos = Integer.parseInt(f[8]);
                    p.skip = Integer.parseInt(f[9]);
                    p.charity = Integer.parseInt(f[10]);
                    for (int k = 0; k < 3; k++) if (f[11 + k].equals("1")) p.left[k] = 0; // older saves: paid or not
                    if (f.length > 15) {
                        p.raise = Integer.parseInt(f[14]);
                        p.extra = Integer.parseInt(f[15]);
                    }
                    if (f.length > 16) p.months = Integer.parseInt(f[16]);
                    if (f.length > 19) for (int k = 0; k < 3; k++) p.left[k] = Integer.parseInt(f[17 + k]);
                    if (f.length > 20) p.target = Integer.parseInt(f[20]);
                    if (f.length > 22) {
                        p.stop = Integer.parseInt(f[21]);
                        p.softUsed = f[22].equals("1");
                    }
                    p.loanLeft = Region.current.loanTerm(); // saves from before debts had terms start them anew
                    if (f.length > 26) {
                        for (int k = 0; k < 3; k++) p.term[k] = Integer.parseInt(f[23 + k]);
                        p.loanLeft = Integer.parseInt(f[26]);
                    }
                    g.players.add(p);
                } else if (f[0].equals("asset")) {
                    Asset a = new Asset(f[1], f[2], Integer.parseInt(f[3]), Integer.parseInt(f[4]), Integer.parseInt(f[5]), Integer.parseInt(f[6]));
                    if (f.length > 10) {
                        a.net = Integer.parseInt(f[7]);
                        a.rate = Double.parseDouble(f[8]);
                        a.monthsLeft = Integer.parseInt(f[9]);
                        a.grace = Integer.parseInt(f[10]);
                    }
                    if (a.mortgage > 0 && a.rate <= 0) a.plainLoan();
                    p.assets.add(a);
                } else if (f[0].equals("deposit")) {
                    p.deposits.add(new Deposit(Region.current.deposits[Integer.parseInt(f[1])], Integer.parseInt(f[2]), Integer.parseInt(f[3])));
                } else if (f[0].equals("spent")) {
                    p.spent.add(f[1]);
                } else if (f[0].equals("stock")) {
                    p.stocks.put(f[1], new int[]{Integer.parseInt(f[2]), Integer.parseInt(f[3])});
                } else if (f[0].equals("log")) {
                    log.add(f[1]);
                }
            }
            if (g == null || head == null || g.players.isEmpty() || head[0] >= g.players.size()) return null;
            g.turn = head[0];
            g.round = head[1];
            g.lastDice = head[2];
            g.goal = head[3];
            g.endMonth = head[4];
            g.extended = head[5] == 1;
            return g;
        } catch (RuntimeException e) {
            return null; // a broken save: start a new game
        }
    }

    private static void line(StringBuilder b, Object... fields) {
        for (int i = 0; i < fields.length; i++) {
            if (i > 0) b.append('\t');
            b.append(String.valueOf(fields[i]).replace('\t', ' ').replace('\n', ' '));
        }
        b.append('\n');
    }

    private static int kindIndex(DepositKind k) {
        for (int i = 0; i < Region.current.deposits.length; i++) if (Region.current.deposits[i] == k) return i;
        return 0;
    }

    private static int indexOf(Region r) {
        for (int i = 0; i < Region.ALL.length; i++) if (Region.ALL[i] == r) return i;
        return 0;
    }

    /** The place of the job in the region's list, or -1 for a job of the person's own salary. */
    private static int jobIndex(Profession job) {
        Profession[] all = Region.current.jobs;
        for (int i = 0; i < all.length; i++) if (all[i] == job) return i;
        return -1;
    }

    static List<String> lastLines(List<String> log, int n) {
        return new ArrayList<String>(log.subList(Math.max(0, log.size() - n), log.size()));
    }
}
