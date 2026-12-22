package tm.baylyk;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static tm.baylyk.Model.money;
import static tm.baylyk.Model.signed;

/**
 * The rules. Each step that waits for someone (a dice animation, a person's answer) goes on
 * through a callback, so the screen never blocks. Bots answer at once through {@link Bot}.
 */
public final class Game {
    public interface Listener {
        void log(String line);

        void changed();

        void later(Runnable r, long ms);

        void ask(Ask a);

        void waitForRoll();

        void over(Player winner);

        /** A turn starts and nothing waits: a good moment to save. */
        void save();
    }

    public interface Answer {
        void done(int option, int number);
    }

    /** A question to the person: a text, buttons, and maybe a number to type. */
    public static final class Ask {
        public String title, message;
        /** Lines under the message: {kind, label, value}. Kinds: h a heading, r a row, + a gain, - a cost, = a total, t a note. */
        public List<String[]> rows = new ArrayList<String[]>();

        Ask row(String kind, String label, String value) {
            rows.add(new String[]{kind, label, value});
            return this;
        }
        public String[] options;
        public boolean number;
        public Say say; // what the typed number would mean, shown while typing
        public int max, value;
        public Answer answer;
    }

    interface Say {
        String say(int number);
    }

    interface Step<T> {
        void run(T item, Runnable next);
    }

    public static final int PAYDAY = 0, DEAL = 1, MARKET = 2, EXPENSE = 3, CHARITY = 4, CHILD = 5, LAYOFF = 6;
    public static final int[] BOARD = {
            PAYDAY, DEAL, EXPENSE, DEAL, CHARITY, DEAL, MARKET, DEAL,
            PAYDAY, DEAL, EXPENSE, DEAL, CHILD, DEAL, MARKET, DEAL,
            PAYDAY, DEAL, EXPENSE, DEAL, LAYOFF, DEAL, MARKET, DEAL};
    public static final String[] CELL_NAMES = {"Зарплата", "Сделка", "Рынок", "Траты", "Добро", "Ребёнок", "Увольн."};
    public static final long STEP_MS = 170;

    final List<Player> players = new ArrayList<Player>();
    int turn, round = 1, lastDice;
    boolean finished, waitingRoll;
    Player winner;
    final Random rnd;
    final Listener ui;
    private final Deck small, big, market, expense;
    private Deck life;

    Game(Random rnd, Listener ui) {
        this.rnd = rnd;
        this.ui = ui;
        Region r = Region.current;
        if (Real.on) {
            small = new Deck(Real.small(), rnd);
            big = new Deck(Real.big(), rnd);
            List<Card> sales = new ArrayList<Card>();
            for (Card c : Cards.market()) {
                Card x = c.in(r);
                if (x.type == Card.SELL) {
                    x.mult = Real.marketMult(x.title);
                    x.text = "Предлагает " + Math.round(x.mult * 100) + "% от цены покупки:";
                }
                sales.add(x);
            }
            market = new Deck(sales, rnd);
            life = new Deck(Real.life(), rnd);
        } else {
            small = new Deck(Cards.small(), r, rnd);
            big = new Deck(Cards.big(), r, rnd);
            market = new Deck(Cards.market(), r, rnd);
        }
        expense = new Deck(Cards.expenses(), r, rnd);
    }

    Player current() {
        return players.get(turn);
    }

    Player human() {
        for (Player p : players) if (!p.bot) return p;
        return null;
    }

    void start() {
        ui.log("Цель: пассивный доход больше всех расходов. Тогда вы финансово свободны.");
        ui.log(Region.current.intro);
        if (Real.on) ui.log(Real.intro());
        for (Player p : players) ui.log(p.name + " — " + p.job.name + ", поток " + signed(p.cashflow()) + " в месяц.");
        startTurn();
    }

    /** Goes on with a game that was read from a save: its turn starts again. */
    void resume() {
        ui.log("Игра продолжается: раунд " + round + ", ходит " + current().name + ".");
        startTurn();
    }

    private void startTurn() {
        if (finished) return;
        Player p = current();
        ui.changed();
        ui.save();
        if (p.skip > 0) {
            p.skip--;
            ui.log(p.name + " ищет работу и пропускает ход.");
            ui.later(new Runnable() {
                public void run() {
                    endTurn();
                }
            }, 900);
            return;
        }
        if (p.bot) {
            ui.later(new Runnable() {
                public void run() {
                    roll();
                }
            }, 700);
        } else {
            waitingRoll = true;
            ui.waitForRoll();
        }
    }

    /** Called by the roll button for a person, by itself for a bot. */
    void roll() {
        if (finished) return;
        waitingRoll = false;
        Player p = current();
        int dice = 1 + rnd.nextInt(6);
        String how = "";
        if (p.charity > 0) {
            p.charity--;
            int second = 1 + rnd.nextInt(6);
            how = " (" + dice + " + " + second + ")";
            dice += second;
        }
        lastDice = dice;
        ui.log(p.name + " бросает кубик: " + dice + how + ".");
        move(p, dice);
    }

    private void move(final Player p, final int steps) {
        if (steps == 0) {
            land(p);
            return;
        }
        p.pos = (p.pos + 1) % BOARD.length;
        if (steps > 1 && BOARD[p.pos] == PAYDAY) payday(p);
        ui.changed();
        ui.later(new Runnable() {
            public void run() {
                move(p, steps - 1);
            }
        }, STEP_MS);
    }

    private void land(final Player p) {
        switch (BOARD[p.pos]) {
            case PAYDAY:
                payday(p);
                done();
                break;
            case DEAL:
                chooseDeal(p);
                break;
            case MARKET:
                market(p);
                break;
            case EXPENSE:
                expense(p);
                break;
            case CHARITY:
                charity(p);
                break;
            case CHILD:
                child(p);
                break;
            default:
                if (Real.on) life(p);
                else layoff(p);
        }
    }

    private void payday(Player p) {
        p.months++;
        int cf = p.cashflow(), loanPay = p.loanPayment();
        if (p.stop > 0) {
            p.stop--;
            int held = p.interest();
            if (held > 0) {
                cf -= held;
                ui.log(p.name + ": банк не выплатил проценты по вкладам, −" + money(held) + ".");
            }
        }
        if (cf >= 0) p.cash = (int) Math.min(Integer.MAX_VALUE / 2, (long) p.cash + cf);
        else pay(p, -cf);
        ui.log(p.name + ": день зарплаты, поток " + signed(cf) + ".");
        boolean owedBank = p.loan > 0;
        p.amortize(loanPay);
        if (owedBank && p.loan == 0) ui.log(p.name + ": кредит банка выплачен, −" + money(loanPay) + " расходов в месяц.");
        for (int i = 0; i < 3; i++) {
            int was = p.left[i], paid = p.payment(i);
            p.month(i);
            if (was > 0 && p.left[i] == 0) ui.log(p.name + ": " + debtName(i) + " выплачен полностью, −" + money(paid) + " расходов в месяц.");
        }
        for (Asset a : p.assets) {
            boolean owed = a.mortgage > 0 && a.rate > 0, easy = a.grace > 0;
            a.month();
            if (owed && a.mortgage == 0) ui.log(p.name + ": кредит за «" + a.name + "» закрыт! Теперь " + signed(a.cf) + " в месяц.");
            else if (owed && easy && a.grace == 0) ui.log(p.name + ": льготный срок за «" + a.name + "» кончился, платёж теперь " + money(a.pay()) + " в месяц.");
        }
        for (Deposit d : p.deposits) {
            d.months++;
            if (d.months % d.kind.term == 0) ui.log(p.name + ": вклад " + money(d.amount) + " дошёл до срока и продлён. Сейчас его можно забрать без потерь.");
        }
        if (Real.on && Region.current.yearly && p.months % 12 == 0 && p.months <= 240) newYear(p);
    }

    /** Once a year in the real mode wages, prices, rents and business profits rise, each at its own rate. Deposits stay as they are. */
    private void newYear(Player p) {
        int up = Math.max(0, Math.min(Model.nice(p.salary() * Region.current.wages), 2 * p.job.salary - p.raise)), more = Model.nice(p.living() * Region.current.prices);
        p.raise += up;
        p.extra += more;
        for (Asset a : p.assets) if (a.net > 0) a.earnMore((int) Math.round(a.net * Region.current.rents));
        ui.log("🗓 " + p.name + ", прошёл год: зарплата +" + money(up) + ", расходы на жизнь +" + money(more) + ", аренда и прибыль +" + Real.percent(Region.current.rents) + ".");
    }

    // ---- Deposits

    boolean openDeposit(Player p, DepositKind kind, int amount) {
        if (amount < kind.min || amount > p.cash) return false;
        p.cash -= amount;
        Deposit d = new Deposit(kind, amount, 0);
        p.deposits.add(d);
        ui.log(p.name + " открывает вклад " + money(amount) + " (" + kind.name + "): +" + money(d.interest()) + " в месяц.");
        ui.changed();
        return true;
    }

    /** Takes a deposit out. Inside a term the interest paid in that term is kept back. */
    boolean closeDeposit(Player p, Deposit d) {
        if (!p.deposits.remove(d)) return false;
        int got = d.amount - d.penalty();
        p.cash += got;
        ui.log(p.name + " забирает вклад: " + money(got) + (d.penalty() > 0 ? " (раньше срока, удержано " + money(d.penalty()) + ")" : "") + ".");
        ui.changed();
        return true;
    }

    /** Pays part of the loan on an asset early; the payment falls, the term stays. */
    boolean payAsset(Player p, Asset a, int amount) {
        int sum = Math.min(amount, Math.min(a.mortgage, p.cash));
        if (sum <= 0 || a.rate <= 0) return false;
        int before = a.pay();
        p.cash -= sum;
        a.mortgage -= sum;
        a.refresh();
        ui.log(p.name + " вносит " + money(sum) + " за «" + a.name + "»: " + (a.mortgage == 0 ? "кредит закрыт." : "осталось " + money(a.mortgage) + ", платёж " + money(before) + " → " + money(a.pay()) + "."));
        ui.changed();
        return true;
    }

    // ---- Deals

    private void chooseDeal(final Player p) {
        if (p.bot) {
            deal(p, Bot.wantsBig(this, p) ? big.draw() : small.draw());
            return;
        }
        Ask a = ask("Возможность", (Real.on ? "Какую сделку посмотреть?\n\nМелкие: квартиры, гараж, участок, небольшой бизнес.\nКрупные: дорогое жильё, доходные дома и большой бизнес." : "Какую сделку посмотреть?\n\nМелкие сделки: взнос до " + money(Region.current.amount(40000)) + ", акции.\nКрупные: взнос от " + money(Region.current.amount(50000)) + " и большой доход."), "Мелкая", "Крупная");
        a.answer = new Answer() {
            public void done(int option, int number) {
                deal(p, option == 0 ? small.draw() : big.draw());
            }
        };
        ui.ask(a);
    }

    private void deal(final Player p, final Card c) {
        if (c.type == Card.STOCK) {
            stock(p, c);
            return;
        }
        if (c.type == Card.SPLIT) {
            for (Player o : players) {
                int[] h = o.stocks.get(c.ticker);
                if (h == null || h[0] == 0) continue;
                h[0] = c.reverse ? h[0] / 2 : (int) Math.min(MAX_SHARES, h[0] * 2L);
                ui.log(o.name + ": теперь " + h[0] + " акций «" + c.ticker + "».");
            }
            ui.log(c.title + ". " + c.text);
            done();
            return;
        }
        // An asset: a flat, a house, land, a business.
        if (c.choice) {
            choose(p, c);
            return;
        }
        if (p.bot) {
            if (Bot.wantsAsset(p, c) && lends(p, c.down) && !downNotOwn(p, c)) buy(p, c);
            else ui.log(p.name + " отказывается: " + c.title + ".");
            done();
            return;
        }
        int need = Math.max(0, c.down - p.cash);
        Ask a = ask(c.title, c.text, need > 0 ? "Кредит и купить" : "Купить", "Отказаться");
        a.row("r", "Цена", money(c.cost));
        a.row("r", "Первый взнос", money(c.down));
        Asset own = new Asset(c);
        if (own.mortgage > 0) {
            a.row("r", "Кредит", money(own.mortgage) + " · " + Real.percent(own.rate) + ", " + own.monthsLeft / 12 + " лет");
            a.row("-", "Платёж по кредиту", signed(-own.pay()));
        }
        a.row("=", "Доход в месяц", signed(c.cf));
        if (own.mortgage > 0) a.row("t", "Платёж уже вычтен. Когда кредит закрыт: " + signed(own.net) + " в месяц.", "");
        if (downNotOwn(p, c)) a.row("-", "Взнос за жильё — только своими деньгами: не хватает " + money(c.down - p.cash), "нельзя");
        else addNeed(a, p, c.down, c.cf, p.cashflow());
        a.answer = new Answer() {
            public void done(int option, int number) {
                if (option == 0) {
                    if (downNotOwn(p, c)) {
                        refuseDown(p, c);
                        return;
                    }
                    if (!lends(p, c.down)) {
                        refuse(p, c.down);
                        return;
                    }
                    buy(p, c);
                }
                Game.this.done();
            }
        };
        ui.ask(a);
    }

    private void buy(Player p, Card c) {
        pay(p, c.down);
        p.assets.add(new Asset(c));
        if (c.offer != null && c.newHome && (c.offer.name.startsWith("Льготная") || c.offer.name.startsWith("Семейная"))) p.softUsed = true;
        ui.log(p.name + " покупает: " + c.title + " (" + signed(c.cf) + " в месяц).");
    }

    /** Why the bank gives no such loan, or null if it does. */
    private String noLoan(Player p, Card way) {
        if (downNotOwn(p, way)) return "взнос только своими деньгами, не хватает " + money(way.down - p.cash);
        if (!incomeCovers(p, way)) return Region.current.maxPayments == 0 ? "ваш месяц ушёл бы в минус" : "все платежи по кредитам были бы больше " + Real.percent(Region.current.maxPayments) + " дохода";
        if (!lends(p, way.down)) return "не хватает " + money(way.down - p.cash) + " на взнос";
        return null;
    }

    /** The bank's look at the income, for a home loan. See Region.maxPayments. */
    static boolean incomeCovers(Player p, Card way) {
        if (!isHome(way.kind) || way.offer == null) return true;
        Region r = Region.current;
        double rent = way.rent * r.rentCounts;
        if (r.maxPayments == 0) return p.cashflow() + Math.min(rent, way.cashCf) - way.offer.pay() >= 0;
        return p.loanPayments() + way.offer.pay() <= (p.gross() + rent) * r.maxPayments;
    }

    /** The real mode: with one of the loans on offer, or for cash. */
    private void choose(final Player p, final Card c) {
        final List<Card> ways = new ArrayList<Card>();
        for (Real.Offer o : Real.offers(p, c)) ways.add(c.with(o));
        if (p.bot) {
            Card best = null;
            for (Card w : ways) if (noLoan(p, w) == null && (best == null || w.cf > best.cf)) best = w;
            int how = Bot.realChoice(p, best, c);
            if (how == 1) buy(p, best);
            else if (how == 2 && lends(p, c.cost + c.fee)) buyForCash(p, c);
            else ui.log(p.name + " отказывается: " + c.title + ".");
            done();
            return;
        }
        String[] options = new String[ways.size() + 2];
        for (int i = 0; i < ways.size(); i++) options[i] = ways.get(i).offer.name;
        options[ways.size()] = "За наличные";
        options[ways.size() + 1] = "Отказаться";
        Ask a = ask(c.title, c.text, options);
        int flow = p.cashflow();
        a.row("r", "Цена", money(c.cost));
        if (c.rent > 0) {
            a.row("+", "Аренда в месяц", signed(c.rent));
            a.row("-", "Коммуналка, налоги, ремонт", signed(-(c.rent - c.cashCf)));
        } else {
            a.row("+", "Прибыль бизнеса в месяц", signed(c.cashCf));
        }
        if (c.cashCf > 0) a.row("t", "Окупится примерно за " + Math.max(1, Math.round(c.cost / (c.cashCf * 12.0))) + " лет", "");

        for (Card w : ways) {
            Real.Offer o = w.offer;
            a.row("h", "🏦 " + o.name, "");
            a.row("r", "Первый взнос", w.down == 0 ? "не нужен" : money(w.down - w.fee));
            if (w.fee > 0) a.row("-", "Налог, нотариус, маклер", signed(-w.fee));
            a.row("r", "Кредит", money(o.loan) + " · " + o.terms());
            a.row("-", "Платёж по кредиту", signed(-o.pay()));
            a.row("=", "Итог в месяц", signed(w.cf));
            if (o.grace > 0) a.row("t", "Первые " + Model.period(o.grace) + " вы платите только проценты. Потом платёж " + money(o.payAfter()) + ", итог " + signed(c.cashCf - o.payAfter()) + " в месяц.", "");
            a.row("t", "Когда кредит закрыт: " + signed(c.cashCf) + " в месяц.", "");
            String no = noLoan(p, w);
            if (no != null) a.row("-", "Банк не даст: " + no, "нельзя");
            else addNeed(a, p, w.down, w.cf, flow);
        }

        a.row("h", "💵 За наличные", "");
        a.row("r", "Заплатить сразу", money(c.cost + c.fee) + (c.fee > 0 ? " с налогом и нотариусом" : ""));
        a.row("=", "Итог в месяц", signed(c.cashCf));
        addNeed(a, p, c.cost + c.fee, c.cashCf, flow);
        if (Region.current.deposits.length > 0) a.row("t", "Для сравнения: " + money(c.cost) + " на вкладе под " + Real.percent(Region.current.deposits[0].rate) + " дали бы " + money((int) (c.cost * Region.current.deposits[0].rate / 12)) + " в месяц" + (Region.current.taxOnInterest == 0 ? "." : " до налога."), "");
        a.row("t", "У вас " + money(p.cash) + ", ваш поток сейчас " + signed(flow) + " в месяц.", "");
        a.answer = new Answer() {
            public void done(int option, int number) {
                if (option < ways.size()) {
                    Card w = ways.get(option);
                    if (downNotOwn(p, w)) {
                        refuseDown(p, w);
                        return;
                    }
                    if (!incomeCovers(p, w)) {
                        ui.log("Банк отказал в ипотеке: " + p.name + " мало зарабатывает для такого платежа.");
                        tell(p, "🏦 Ипотеку не дали", (Region.current.maxPayments == 0 ? "После платежа " + money(w.offer.pay()) + " ваш месяц ушёл бы в минус, а банк считает весь бюджет семьи."
                                : "Платежи по всем кредитам стали бы " + money(p.loanPayments() + w.offer.pay()) + " в месяц, а банк разрешает не больше " + Real.percent(Region.current.maxPayments) + " дохода: "
                                + money((int) ((p.gross() + w.rent * Region.current.rentCounts) * Region.current.maxPayments)) + ".") + " Увеличьте доход или закройте другие долги.");
                        return;
                    }
                    if (!lends(p, w.down)) {
                        refuse(p, w.down);
                        return;
                    }
                    buy(p, w);
                } else if (option == ways.size()) {
                    if (!lends(p, c.cost + c.fee)) {
                        refuse(p, c.cost + c.fee);
                        return;
                    }
                    buyForCash(p, c);
                }
                Game.this.done();
            }
        };
        ui.ask(a);
    }

    static boolean isHome(String kind) {
        return Cards.FLAT.equals(kind) || Cards.HOUSE.equals(kind) || Cards.BLOCK.equals(kind) || Cards.GARAGE.equals(kind);
    }

    /** Where the first payment of a home loan must be the buyer's own cash, and it is not there. */
    static boolean downNotOwn(Player p, Card c) {
        return (Region.current.ownDown || Real.on) && isHome(c.kind) && c.cost > c.down - c.fee && p.cash < c.down;
    }

    /** True if the cash, with what the bank still lends, covers this sum. */
    boolean lends(Player p, int now) {
        int need = now - p.cash;
        return need <= 0 || roundUp(need) <= canLend(p);
    }

    /** The bank says no: a sheet for the person, a line for the log; the turn ends. */
    private void refuse(Player p, int now) {
        String why = "Нужно " + money(now) + ", у вас " + money(p.cash) + ". Банк даёт не больше " + money(Region.current.max()) + " на человека"
                + (p.loan > 0 ? ", а у вас уже кредит " + money(p.loan) : "") + ". Можно занять ещё " + money(canLend(p)) + ".";
        ui.log("Банк отказал: " + p.name + " не может занять столько.");
        tell(p, "🏦 Банк отказал", why);
    }

    private void refuseDown(Player p, Card c) {
        ui.log("Банк отказал в ипотеке: " + p.name + " не хватает своих денег на первый взнос.");
        tell(p, "🏦 Ипотеку не дали", "Первый взнос " + money(c.down) + " (" + Math.round(100.0 * c.down / c.cost) + "% цены" + (c.fee > 0 ? " вместе с налогом и нотариусом" : "") + ") банк принимает только из ваших наличных, не в долг. У вас " + money(p.cash)
                + ": не хватает " + money(c.down - p.cash) + ". Копите или продайте что-нибудь.");
    }

    /** If the cash does not cover what is paid at once: the bank loan for the rest, and the flow after it all. */
    private void addNeed(Ask a, Player p, int now, int monthly, int flow) {
        int need = now - p.cash;
        if (need <= 0) {
            a.row("t", "Хватает наличных. Ваш поток станет " + signed(flow + monthly) + " в месяц.", "");
            return;
        }
        if (!lends(p, now)) {
            a.row("-", "Не хватает " + money(need) + ", а банк даст только " + money(canLend(p)), "нельзя");
            return;
        }
        int loan = roundUp(need), pay = Player.paymentFor(loan);
        a.row("-", "Не хватает " + money(need) + ": кредит " + money(loan) + " под " + Real.percent(Region.current.rate()), signed(-pay));
        a.row("t", "Ваш поток станет " + signed(flow + monthly - pay) + " в месяц" + (flow + monthly - pay < 0 ? " — минус, каждый месяц придётся занимать!" : "."), "");
    }

    private void buyForCash(Player p, Card c) {
        pay(p, c.cost + c.fee);
        p.assets.add(new Asset(c, true));
        ui.log(p.name + " покупает за наличные: " + c.title + " (" + signed(c.cashCf) + " в месяц).");
    }

    // ---- Stocks: the one whose turn it is may buy or sell; everyone else may sell at the same price.

    private void stock(final Player p, final Card c) {
        ui.log(c.title + " по " + money(c.price) + ". " + c.text);
        final Runnable others = new Runnable() {
            public void run() {
                List<Player> holders = new ArrayList<Player>();
                for (Player o : players) if (o != p && o.shares(c.ticker) > 0) holders.add(o);
                each(holders, new Step<Player>() {
                    public void run(final Player o, final Runnable next) {
                        if (o.bot) {
                            if (Bot.sellsStock(o, c)) sellStock(o, c, o.shares(c.ticker));
                            next.run();
                            return;
                        }
                        Ask a = ask(c.title, "Другой игрок вытянул карту этой компании, и вы тоже можете продать.\n" + c.text, "Продать все", "Оставить");
                        stake(a, o, c);
                        a.answer = new Answer() {
                            public void done(int option, int number) {
                                if (option == 0) sellStock(o, c, o.shares(c.ticker));
                                next.run();
                            }
                        };
                        ui.ask(a);
                    }
                }, new Runnable() {
                    public void run() {
                        done();
                    }
                });
            }
        };
        if (p.bot) {
            int move = Bot.stockMove(p, c);
            if (move > 0) buyStock(p, c, move);
            else if (move < 0) sellStock(p, c, -move);
            others.run();
            return;
        }
        final int held = p.shares(c.ticker), canBuy = p.cash / c.price;
        String msg = c.text + "\n\nЦена: " + money(c.price) + " за акцию.\nДенег хватит на " + canBuy + " шт."
                + (Real.on ? (Real.dividend(c.ticker, 1000) > 0 ? "\nДивиденды: " + money(Real.dividend(c.ticker, 1000)) + " в месяц на 1000 акций." : "\nДивидендов нет: зарабатывают, продав дороже.")
                : "\nАкции не дают дохода каждый месяц: на них зарабатывают, продав дороже.");
        Ask a = held > 0 ? ask(c.title, msg, "Купить", "Продать", "Пропустить") : ask(c.title, msg, "Купить", "Пропустить");
        if (held > 0) stake(a, p, c);
        a.row("t", "Продать можно, когда карта этой компании выпадет снова, у любого игрока. На клетке «Рынок» акции не продают.", "");
        a.row("h", "Сколько штук?", "");
        a.say = new Say() {
            public String say(int n) {
                if (n <= 0) return "Впишите, сколько акций.";
                String buy = n > canBuy ? "Купить: денег хватит только на " + canBuy + " шт." : "Купить " + n + " шт.: заплатите " + money((long) n * c.price) + ".";
                if (held == 0) return buy;
                int k = Math.min(n, held);
                long got = (long) k * c.price, gain = got - paidFor(p, c.ticker, k);
                return buy + "\nПродать " + k + " шт.: получите " + money(got) + ", " + (gain >= 0 ? "прибыль " : "убыток ") + money(Math.abs(gain)) + ".";
            }
        };
        a.number = true;
        a.max = Math.max(canBuy, held);
        a.value = held > 0 ? held : Math.min(canBuy, 100);
        a.answer = new Answer() {
            public void done(int option, int number) {
                if (option == 0) buyStock(p, c, Math.min(number, canBuy));
                else if (option == 1 && held > 0) sellStock(p, c, Math.min(number, held));
                others.run();
            }
        };
        ui.ask(a);
    }

    /** What the owner paid for n of the shares, at the average price. */
    static long paidFor(Player p, String ticker, int n) {
        int[] h = p.stocks.get(ticker);
        return h == null || h[0] == 0 ? 0 : (long) h[1] * n / h[0];
    }

    /** The shares the player has: what they cost then, what they cost now, and the gain. */
    private static void stake(Ask a, Player p, Card c) {
        int n = p.shares(c.ticker);
        long paid = paidFor(p, c.ticker, n), now = (long) n * c.price, gain = now - paid;
        a.row("h", "Ваши акции: " + n + " шт.", "");
        a.row("r", "Вы покупали за акцию, в среднем", Model.price((double) paid / n));
        a.row("r", "Цена сейчас за акцию", money(c.price));
        a.row("r", "Вы заплатили за все", money(paid));
        a.row("r", "Сейчас за все дают", money(now));
        a.row("=", gain >= 0 ? "Прибыль, если продать все" : "Убыток, если продать все", signed(gain) + (paid > 0 ? " (" + (gain >= 0 ? "+" : "−") + Math.round(Math.abs(gain) * 100.0 / paid) + "%)" : ""));
    }

    static final int MAX_SHARES = 1000000;

    private void buyStock(Player p, Card c, int n) {
        int[] held = p.stocks.get(c.ticker);
        n = Math.min(n, MAX_SHARES - (held == null ? 0 : held[0]));
        if (n <= 0) return;
        p.cash -= n * c.price;
        int[] h = p.stocks.get(c.ticker);
        if (h == null) p.stocks.put(c.ticker, h = new int[2]);
        h[0] += n;
        h[1] += n * c.price;
        ui.log(p.name + " покупает " + n + " акций «" + c.ticker + "» за " + money(n * c.price) + ".");
    }

    private void sellStock(Player p, Card c, int n) {
        int[] h = p.stocks.get(c.ticker);
        if (h == null || n <= 0) return;
        n = Math.min(n, h[0]);
        int paid = h[0] == 0 ? 0 : (int) ((long) h[1] * n / h[0]);
        h[0] -= n;
        h[1] -= paid;
        long got = (long) n * c.price;
        p.cash = (int) Math.min(Integer.MAX_VALUE / 2, p.cash + got); // a cap far above any real fortune, so the sum never wraps
        ui.log(p.name + " продаёт " + n + " акций «" + c.ticker + "» за " + money(got) + " (" + (got >= paid ? "прибыль " : "убыток ") + money(Math.abs(got - paid)) + ").");
    }

    // ---- Market

    private void market(final Player p) {
        final Card c = market.draw();
        if (c.type == Card.BONUS) {
            ui.log("Рынок: " + c.title + ". " + c.text);
            Ask n = news(c, c.text);
            boolean mine = false;
            for (Player o : players) {
                for (Asset a : o.assets) {
                    if (!a.kind.equals(c.kind)) continue;
                    int was = a.cf;
                    a.earnMore(c.amount);
                    if (o.bot) continue;
                    if (!mine) n.row("h", "Ваш доход вырос", "");
                    mine = true;
                    n.row("+", a.name, signed(was) + " → " + signed(a.cf));
                }
            }
            if (!mine) nothing(n, c);
            show(n, !p.bot || mine);
            return;
        }
        if (c.type == Card.DAMAGE) {
            ui.log("Рынок: " + c.title + ". " + c.text + " " + money(c.amount) + ".");
            Ask n = news(c, c.text + " " + money(c.amount) + ".");
            boolean mine = false;
            for (Player o : players) {
                for (Asset a : o.assets) {
                    if (a.kind.equals(c.kind)) {
                        String where = spend(o, c.amount, "🏚 " + c.title);
                        if (!o.bot) {
                            mine = true;
                            n.row("-", "Вы заплатили", signed(-c.amount));
                            n.row("t", where.trim(), "");
                        }
                        ui.log(o.name + " платит " + money(c.amount) + ".");
                        break;
                    }
                }
            }
            if (!mine) nothing(n, c);
            show(n, !p.bot || mine);
            return;
        }
        ui.log("Рынок: " + c.title + ".");
        // Each asset of this kind, of each player, gets the offer.
        List<Object[]> offers = new ArrayList<Object[]>();
        for (Player o : players) for (Asset a : o.assets) if (a.kind.equals(c.kind)) offers.add(new Object[]{o, a});
        boolean own = false;
        for (Object[] o : offers) if (!((Player) o[0]).bot) own = true;
        final boolean mine = own;
        if (offers.isEmpty()) ui.log("Ни у кого нет: " + c.kind.toLowerCase() + ".");
        each(offers, new Step<Object[]>() {
            public void run(Object[] item, final Runnable next) {
                final Player o = (Player) item[0];
                final Asset a = (Asset) item[1];
                final int price = c.offerFor(a), gain = price - a.mortgage;
                if (o.bot) {
                    if (Bot.sellsAsset(o, a, price)) sellAsset(o, a, price);
                    next.run();
                    return;
                }
                Ask q = ask("Рынок: " + c.title, c.text + " " + money(price) + ".", "Продать", "Оставить");
                q.row("h", a.name, "");
                q.row("r", "Вы купили за", money(a.cost));
                q.row("r", "Вам предлагают", money(price));
                q.row(price >= a.cost ? "+" : "-", price >= a.cost ? "Дороже покупки на" : "Дешевле покупки на", money(Math.abs((long) price - a.cost)));
                if (a.mortgage > 0) q.row("-", "Из них закроется кредит", signed(-a.mortgage));
                q.row("=", gain >= 0 ? "Вы получите на руки" : "Придётся доплатить банку", signed(gain));
                q.row("t", a.cf >= 0 ? "Этот актив даёт " + signed(a.cf) + " в месяц. После продажи этих денег не будет." : "Этот актив забирает " + money(-a.cf) + " в месяц. После продажи этот расход исчезнет.", "");
                q.answer = new Answer() {
                    public void done(int option, int number) {
                        if (option == 0) sellAsset(o, a, price);
                        next.run();
                    }
                };
                ui.ask(q);
            }
        }, new Runnable() {
            public void run() {
                if (mine || p.bot) {
                    done();
                    return;
                }
                Ask n = news(c, c.mult > 0 ? c.text.replace(":", "") + "." : c.text + " " + money(c.price) + ".");
                nothing(n, c);
                show(n, true);
            }
        });
    }

    /** A sheet about a market card. The rows say what it means for the person. */
    private Ask news(Card c, String text) {
        return ask("Рынок: " + c.title, text, "Понятно");
    }

    private void nothing(Ask n, Card c) {
        n.row("h", "Вас это не касается", "");
        n.row("t", "Карта действует на того, у кого есть: " + c.kind.toLowerCase() + ". У вас такого нет, поэтому ничего не меняется.", "");
        n.row("t", "«Рынок» — это новость для всех игроков сразу: покупатель хочет купить ваш актив, доход растёт или нужен ремонт.", "");
    }

    /** Shows the sheet if the person should see it, and ends the turn. */
    private void show(Ask n, boolean seen) {
        ui.changed();
        if (!seen) {
            done();
            return;
        }
        n.answer = new Answer() {
            public void done(int option, int number) {
                Game.this.done();
            }
        };
        ui.ask(n);
    }

    private void sellAsset(Player p, Asset a, int price) {
        p.assets.remove(a);
        int gain = price - a.mortgage;
        if (gain >= 0) p.cash += gain;
        else pay(p, -gain); // the sale does not cover the mortgage: the rest is paid to the bank
        ui.log(p.name + " продаёт: " + a.name + " за " + money(price) + ", на руки " + money(price - a.mortgage) + ".");
    }

    // ---- Other cells

    private void expense(Player p) {
        Card c = expense.draw();
        int amount = c.amount + Model.nice(p.salary() / 20.0 / Region.current.amount(100)) * Region.current.amount(100);
        String where = spend(p, amount, "🧾 " + c.title);
        ui.log(p.name + ": траты — " + c.title.toLowerCase() + ", " + money(amount) + ".");
        tell(p, "🧾 Траты: " + c.title, "Деньги ушли на: " + c.title.toLowerCase() + ".\nСумма: " + money(amount) + "." + where);
    }

    /**
     * Pays a cost that came by surprise and keeps it in the player's list of costs.
     * Returns a line for the person: how much is left, and a bank loan if cash did not cover it.
     */
    String spend(Player p, int amount, String what) {
        int loanBefore = p.loan;
        pay(p, amount);
        int took = p.loan - loanBefore;
        p.spent.add(what + ": −" + money(amount) + (took > 0 ? " (кредит " + money(took) + ")" : ""));
        while (p.spent.size() > 12) p.spent.remove(0);
        return "\n\nОсталось наличных: " + money(p.cash) + "." + (took > 0 ? "\nНаличных не хватило: банк дал кредит " + money(took) + ", платёж " + money(Player.paymentFor(took)) + " в месяц." : "");
    }

    /** A sheet for the person with what happened; a bot just goes on. Ends the turn. */
    private void tell(Player p, String title, String text) {
        ui.changed();
        if (p.bot) {
            done();
            return;
        }
        Ask a = ask(title, text, "Понятно");
        a.answer = new Answer() {
            public void done(int option, int number) {
                Game.this.done();
            }
        };
        ui.ask(a);
    }

    private void charity(final Player p) {
        final int gift = Math.max(Region.current.amount(100), Model.nice(p.income() / 10.0));
        if (p.bot) {
            if (Bot.gives(p, gift)) give(p, gift);
            else ui.log(p.name + " не делает пожертвование.");
            done();
            return;
        }
        Ask a = ask("Благотворительность", "Пожертвуйте 10% дохода: " + money(gift) + ".\nЗа это 3 хода вы бросаете 2 кубика и идёте быстрее.", "Пожертвовать", "Отказаться");
        a.answer = new Answer() {
            public void done(int option, int number) {
                if (option == 0) give(p, gift);
                Game.this.done();
            }
        };
        ui.ask(a);
    }

    private void give(Player p, int gift) {
        spend(p, gift, "❤️ Пожертвование");
        p.charity = 3;
        ui.log(p.name + " жертвует " + money(gift) + ": 3 хода с двумя кубиками.");
    }

    private void child(Player p) {
        if (p.children < 3) {
            p.children++;
            ui.log(p.name + ": в семье пополнение! Расходы +" + money(p.job.child) + " в месяц.");
        } else {
            ui.log(p.name + ": семейный праздник, без новых расходов.");
        }
        done();
    }

    /** The real mode: an event of life, told to the person in a sheet, and to the log for everyone. */
    private void life(final Player p) {
        Card c = life.draw();
        String what;
        switch (c.life) {
            case Real.RAISE: {
                int up = Math.min(Model.nice(p.salary() * 0.07), p.job.salary - p.raise); // at most twice the first salary
                if (up <= 0) {
                    what = "зарплата и так уже вдвое выше начальной, повышения нет";
                    break;
                }
                p.raise += up;
                what = "зарплата +" + money(up) + " в месяц";
                break;
            }
            case Real.COURSES: {
                int cost = Model.nice(p.salary() / 3.0), up = Math.max(0, Math.min(Model.nice(p.salary() * 0.05), p.job.salary - p.raise));
                spend(p, cost, "📅 Курсы");
                p.raise += up;
                what = "учёба " + money(cost) + ", зарплата +" + money(up) + " в месяц";
                break;
            }
            case Real.BONUS:
                p.cash += p.salary();
                what = "+" + money(p.salary());
                break;
            case Real.INFLATION: {
                int up = Math.min(Model.nice(p.living() * 0.05), p.job.other - p.extra); // at most twice the first costs
                p.extra += Math.max(0, up);
                what = "расходы +" + money(up) + " в месяц";
                break;
            }
            case Real.VACANCY: {
                Asset best = null;
                for (Asset a : p.assets) if (!a.kind.equals(Cards.BIZ) && !a.kind.equals(Cards.LAND) && (best == null || a.cost > best.cost)) best = a;
                if (best == null) {
                    what = "у вас нет сданного жилья, ничего не случилось";
                    break;
                }
                int rent = Model.nice(best.cost * 0.005);
                spend(p, rent, "📅 " + best.name + ": простой без аренды");
                what = best.name + ": без аренды месяц, −" + money(rent);
                break;
            }
            case Real.PROPERTY_TAX: {
                long value = 0;
                for (Asset a : p.assets) if (!a.kind.equals(Cards.BIZ)) value += a.cost;
                if (value == 0) {
                    what = "у вас нет недвижимости, платить нечего";
                    break;
                }
                int tax = Model.nice(value * 0.003);
                spend(p, tax, "📅 Налог на имущество");
                what = "налог " + money(tax);
                break;
            }
            case Real.REFINANCE: {
                Real.Params rp = Real.params();
                int saved = 0;
                for (Asset a : p.assets) {
                    if (a.mortgage <= 0) continue;
                    if (a.rate > 0) {
                        int was = a.cf;
                        a.rate = Math.max(0.005, a.rate - 0.01);
                        a.refresh();
                        saved += a.cf - was;
                        continue;
                    }
                    boolean biz = a.kind.equals(Cards.BIZ);
                    double rate = biz ? rp.bizRate : rp.mortRate;
                    int years = biz ? 10 : rp.mortYears;
                    int less = Real.pmt(a.mortgage, rate, years) - Real.pmt(a.mortgage, Math.max(0.005, rate - 0.01), years);
                    a.cf += less;
                    saved += less;
                }
                what = saved > 0 ? "платежи меньше на " + money(saved) + " в месяц" : "у вас нет кредитов на жильё и бизнес";
                break;
            }
            case Real.BANK_STOP:
                if (p.deposits.isEmpty()) {
                    what = "у вас нет вкладов, вас это не касается";
                    break;
                }
                p.stop = 3;
                what = "3 месяца без процентов, −" + money(p.interest()) + " каждый месяц. Сами вклады целы";
                break;
            case Real.ILLNESS: {
                int cost = Model.nice(p.expenses() / 2.0);
                spend(p, cost, "📅 Лечение");
                what = "−" + money(cost);
                break;
            }
            case Real.WEDDING: {
                int cost = p.salary();
                spend(p, cost, "📅 Свадьба родственника");
                what = "−" + money(cost);
                break;
            }
            default: {
                int back = Model.nice(p.taxes() / 2.0);
                p.cash += back;
                what = "+" + money(back);
            }
        }
        ui.log(p.name + ": " + c.title.toLowerCase() + " — " + what + ".");
        ui.changed();
        if (p.bot) {
            done();
            return;
        }
        Ask a = ask("📅 " + c.title, c.text + "\n\nИтог: " + what + ".", "Понятно");
        a.answer = new Answer() {
            public void done(int option, int number) {
                Game.this.done();
            }
        };
        ui.ask(a);
    }

    private void layoff(Player p) {
        int amount = p.expenses();
        String where = spend(p, amount, "⚠️ Месяц без работы");
        p.skip = 2;
        ui.log(p.name + " теряет работу: платит расходы месяца " + money(amount) + " и пропускает 2 хода.");
        tell(p, "⚠️ Увольнение", "Вы потеряли работу. Месяц без зарплаты: все расходы месяца " + money(amount) + " — из своих денег. 2 хода вы ищете работу." + where);
    }

    // ---- Money

    /** Bank loans come in round steps: 1000 in most regions. */
    static int loanStep() {
        return Region.current.loanStep;
    }

    static int roundUp(int need) {
        int step = loanStep();
        return ((need + step - 1) / step) * step;
    }

    /** Pays from cash; what is missing comes as a bank loan, in steps of loanStep(), at the region's rate. */
    void pay(Player p, int amount) {
        if (p.cash < amount) {
            int loan = roundUp(amount - p.cash);
            p.borrow(loan);
            p.cash += loan;
            ui.log(p.name + " берёт кредит в банке: " + money(loan) + ".");
        }
        p.cash -= amount;
    }

    /** How much more the bank will lend this player; MAX_VALUE where there is no limit. */
    static int canLend(Player p) {
        int max = Region.current.max();
        return max == 0 ? Integer.MAX_VALUE : Math.max(0, max - p.loan);
    }

    boolean takeLoan(Player p, int amount) {
        if (amount <= 0) return false;
        int sum = Math.min(roundUp(amount), canLend(p) / loanStep() * loanStep());
        if (sum <= 0) {
            ui.log("Банк отказал: " + p.name + " уже взял кредит на всю сумму лимита " + money(Region.current.max()) + ".");
            return false;
        }
        p.borrow(sum);
        p.cash += sum;
        ui.log(p.name + " берёт кредит " + money(sum) + ".");
        ui.changed();
        return true;
    }

    /** Pays back up to amount of the bank loan, as far as the cash goes. */
    boolean repayLoan(Player p, int amount) {
        int sum = Math.min(amount, Math.min(p.loan, p.cash));
        if (sum <= 0) return false;
        p.loan -= sum;
        p.cash -= sum;
        ui.log(p.name + " гасит кредит " + money(sum) + (p.loan == 0 ? ": кредит погашен полностью." : ", осталось " + money(p.loan) + "."));
        ui.changed();
        return true;
    }

    static final int HOME = 0, CAR = 1, CARD = 2;

    int debt(Player p, int which) {
        return p.left[which];
    }

    boolean payOff(Player p, int which) {
        return p.left[which] > 0 && p.cash >= p.left[which] && payDebt(p, which, p.left[which]);
    }

    static String debtName(int which) {
        return which == HOME ? "кредит за жильё" : which == CAR ? "автокредит" : "долг «" + Region.current.cardName + "»";
    }

    /** Pays part of a debt early, as far as the cash goes; the monthly payment falls in proportion. */
    boolean payDebt(Player p, int which, int amount) {
        int sum = Math.min(amount, Math.min(p.left[which], p.cash));
        if (sum <= 0) return false;
        int before = p.payment(which);
        p.cash -= sum;
        p.left[which] -= sum;
        ui.log(p.name + " вносит " + money(sum) + " за " + debtName(which) + (p.left[which] == 0 ? ": долг закрыт, −" + money(before) + " расходов в месяц."
                : ": осталось " + money(p.left[which]) + ", платёж " + money(before) + " → " + money(p.payment(which)) + "."));
        ui.changed();
        return true;
    }

    // ---- Turn end

    // After a win the game can go on: for a bigger goal, or for a number of years.
    int goal = 1;      // passive income must pass the costs this many times; 0: no such goal, only time
    int endMonth;      // above 0: the game ends when the person has lived this many months
    boolean extended;  // the game already went on once

    boolean reached(Player o) {
        if (goal == 1) return o.free();
        return goal > 1 && o.target > 0 && o.steady() >= o.target;
    }

    /** Goes on after a win: with a new goal (times the costs), or for some more years. */
    void extend(int newGoal, int years) {
        extended = true;
        finished = false;
        winner = null;
        goal = newGoal;
        // The next stage: passive income as big as the whole income of the first stage (salary and passive), times the goal.
        for (Player o : players) o.target = newGoal > 1 ? newGoal * o.income() : 0;
        Player h = human();
        if (years > 0 && h != null) endMonth = h.months + years * 12;
        ui.log(newGoal > 1 ? "Игра продолжается. Новая цель: пассивный доход в " + newGoal + " раз больше всего дохода первого этапа (зарплата + пассивный)." + (h != null ? " Ваша цель: " + money(h.target) + " в месяц." : "")
                : "Игра продолжается ещё " + years + " лет. Потом посмотрим, кто богаче.");
        ui.later(new Runnable() {
            public void run() {
                endTurn();
            }
        }, 300);
    }

    private void done() {
        if (finished) return;
        Player p = current();
        if (p.bot) Bot.tidy(this, p);
        for (Player o : players) {
            if (reached(o)) {
                finished = true;
                winner = o;
                ui.changed();
                ui.log(o.name + (goal > 1 ? " — цель ×" + goal + "! " : " — финансовая свобода! ") + "Пассивный доход " + money(o.passive()) + ", расходы " + money(o.expenses()) + ".");
                ui.over(o);
                return;
            }
        }
        Player h = human();
        if (endMonth > 0 && h != null && h.months >= endMonth) {
            finished = true;
            ui.changed();
            ui.log("Время вышло: прошло " + Model.period(h.months) + ".");
            ui.over(null);
            return;
        }
        ui.changed();
        ui.later(new Runnable() {
            public void run() {
                endTurn();
            }
        }, 450);
    }

    private void endTurn() {
        turn = (turn + 1) % players.size();
        if (turn == 0) round++;
        startTurn();
    }

    private <T> void each(final List<T> items, final Step<T> step, final Runnable done) {
        eachFrom(items, 0, step, done);
    }

    private <T> void eachFrom(final List<T> items, final int i, final Step<T> step, final Runnable done) {
        if (i >= items.size()) {
            done.run();
            return;
        }
        step.run(items.get(i), new Runnable() {
            public void run() {
                eachFrom(items, i + 1, step, done);
            }
        });
    }

    private static Ask ask(String title, String message, String... options) {
        Ask a = new Ask();
        a.title = title;
        a.message = message;
        a.options = options;
        return a;
    }
}
