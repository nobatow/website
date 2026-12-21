package tm.baylyk;

import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;

/** Plain data of the game: professions, players, assets, cards and decks. No Android code here. */
final class Model {
    private Model() {
    }

    static String money(long v) {
        return (v < 0 ? "−$" : "$") + NumberFormat.getIntegerInstance(Locale.US).format(Math.abs(v));
    }

    static String signed(long v) {
        return (v >= 0 ? "+" : "−") + money(Math.abs(v));
    }
}

/** A job: monthly salary and costs, starting savings and debts. */
final class Profession {
    final String name;
    final int salary, tax, home, car, card, other, child, savings, homeDebt, carDebt, cardDebt;

    Profession(String name, int salary, int tax, int home, int car, int card, int other, int child, int savings, int homeDebt, int carDebt, int cardDebt) {
        this.name = name;
        this.salary = salary;
        this.tax = tax;
        this.home = home;
        this.car = car;
        this.card = card;
        this.other = other;
        this.child = child;
        this.savings = savings;
        this.homeDebt = homeDebt;
        this.carDebt = carDebt;
        this.cardDebt = cardDebt;
    }

    // Monthly US dollars, late 2026. Salaries: BLS medians, May 2025. Tax: federal, state and payroll together.
    // Home: a 30-year mortgage at 7.15% (Freddie Mac, Dec 2026). Car: 60 months at 7.5%. Credit card: 22% APR, about 3% a month as the minimum.
    static final Profession[] ALL = {
            //            name            salary  tax  home  car  card other child savings homeDebt carDebt cardDebt
            new Profession("Учитель",        5330, 1170, 1620, 500, 180, 1400, 350,  4000, 240000, 25000,  6000),
            new Profession("Дальнобойщик",   4890, 1030, 1490, 700, 150, 1300, 350,  3000, 220000, 35000,  5000),
            new Profession("Медсестра",      8130, 1950, 2030, 600, 210, 1800, 450,  6000, 300000, 30000,  7000),
            new Profession("Инженер",        8680, 2260, 2570, 700, 240, 1900, 500, 10000, 380000, 35000,  8000),
            new Profession("Программист",   11330, 3170, 3380, 800, 300, 2400, 550, 15000, 500000, 40000, 10000),
            new Profession("Врач",          20350, 6510, 5400, 1200, 450, 3500, 650, 20000, 800000, 60000, 15000),
    };
}

/** Something a player owns that brings money each month. */
final class Asset {
    final String name, kind;
    final int cost, down, mortgage;
    int cf;

    Asset(Card c) {
        name = c.title;
        kind = c.kind;
        cost = c.cost;
        down = c.down;
        mortgage = c.cost - c.down;
        cf = c.cf;
    }
}

final class Player {
    final String name;
    final boolean bot;
    final int color;
    final Profession job;
    int cash, children, loan, pos, skip, charity;
    boolean homePaid, carPaid, cardPaid;
    final List<Asset> assets = new ArrayList<Asset>();
    final Map<String, int[]> stocks = new HashMap<String, int[]>(); // ticker: {shares, total paid}

    Player(String name, boolean bot, int color, Profession job) {
        this.name = name;
        this.bot = bot;
        this.color = color;
        this.job = job;
        this.cash = job.savings;
    }

    int passive() {
        int sum = 0;
        for (Asset a : assets) sum += a.cf;
        return sum;
    }

    static final double LOAN_RATE = 0.12, LOAN_PAY = 0.0471; // a year; a month, of the debt left (a 2-year personal loan at 12%, Fed: 11.9%)

    int loanPayment() {
        return loan == 0 ? 0 : (int) Math.ceil(loan * LOAN_PAY);
    }

    /** After a payday: the part of the payment above the interest lowers the debt. */
    void amortize(int paid) {
        if (loan == 0) return;
        loan -= Math.max(0, paid - (int) Math.round(loan * LOAN_RATE / 12));
        if (loan < 100) loan = 0;
    }

    static int paymentFor(int loan) {
        return (int) Math.ceil(loan * LOAN_PAY);
    }

    int expenses() {
        return job.tax + (homePaid ? 0 : job.home) + (carPaid ? 0 : job.car) + (cardPaid ? 0 : job.card) + job.other + children * job.child + loanPayment();
    }

    int income() {
        return job.salary + passive();
    }

    int cashflow() {
        return income() - expenses();
    }

    /** Free when the money that comes in by itself pays for all costs. */
    boolean free() {
        return passive() > expenses();
    }

    int shares(String ticker) {
        int[] h = stocks.get(ticker);
        return h == null ? 0 : h[0];
    }

    int stockValue(String ticker, int price) {
        return shares(ticker) * price;
    }
}

final class Card {
    static final int ASSET = 0, STOCK = 1, SPLIT = 2, SELL = 3, BONUS = 4, DAMAGE = 5, EXPENSE = 6;

    int type;
    String title, text, kind, ticker;
    int cost, down, cf, price, amount;
    double mult;
    boolean reverse;

    static Card asset(String title, String kind, int cost, int down, int cf, String text) {
        Card c = new Card();
        c.type = ASSET;
        c.title = title;
        c.kind = kind;
        c.cost = cost;
        c.down = down;
        c.cf = cf;
        c.text = text;
        return c;
    }

    static Card stock(String ticker, int price, String text) {
        Card c = new Card();
        c.type = STOCK;
        c.title = "Акции «" + ticker + "»";
        c.ticker = ticker;
        c.price = price;
        c.text = text;
        return c;
    }

    static Card split(String ticker, boolean reverse) {
        Card c = new Card();
        c.type = SPLIT;
        c.ticker = ticker;
        c.reverse = reverse;
        c.title = reverse ? "Обратный сплит «" + ticker + "»" : "Сплит акций «" + ticker + "»";
        c.text = reverse ? "Компания объединяет акции: у всех владельцев их становится вдвое меньше." : "Компания делит акции: у всех владельцев их становится вдвое больше.";
        return c;
    }

    static Card sell(String title, String kind, int price, double mult, String text) {
        Card c = new Card();
        c.type = SELL;
        c.title = title;
        c.kind = kind;
        c.price = price;
        c.mult = mult;
        c.text = text;
        return c;
    }

    static Card bonus(String title, String kind, int amount, String text) {
        Card c = new Card();
        c.type = BONUS;
        c.title = title;
        c.kind = kind;
        c.amount = amount;
        c.text = text;
        return c;
    }

    static Card damage(String title, String kind, int amount, String text) {
        Card c = new Card();
        c.type = DAMAGE;
        c.title = title;
        c.kind = kind;
        c.amount = amount;
        c.text = text;
        return c;
    }

    static Card expense(String title, int amount) {
        Card c = new Card();
        c.type = EXPENSE;
        c.title = title;
        c.amount = amount;
        return c;
    }

    /** What an owner gets for an asset of this kind: a set price, or a share of its cost. */
    int offerFor(Asset a) {
        return mult > 0 ? (int) Math.round(a.cost * mult) : price;
    }
}

final class Deck {
    private final List<Card> cards;
    private final Random rnd;
    private int next;

    Deck(List<Card> cards, Random rnd) {
        this.cards = new ArrayList<Card>(cards);
        this.rnd = rnd;
        Collections.shuffle(this.cards, rnd);
    }

    Card draw() {
        if (next >= cards.size()) {
            Collections.shuffle(cards, rnd);
            next = 0;
        }
        return cards.get(next++);
    }
}
