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
        return NumberFormat.getIntegerInstance(new Locale("ru")).format(v) + " TMT";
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

    static final Profession[] ALL = {
            new Profession("Учитель", 3300, 500, 400, 100, 100, 800, 150, 1200, 40000, 5000, 3000),
            new Profession("Медсестра", 3000, 450, 400, 100, 120, 750, 150, 1500, 35000, 5000, 4000),
            new Profession("Водитель такси", 2800, 400, 350, 300, 100, 700, 150, 1000, 30000, 15000, 3000),
            new Profession("Инженер", 5000, 900, 700, 200, 150, 1100, 250, 2000, 70000, 10000, 5000),
            new Profession("Менеджер", 6000, 1100, 900, 250, 200, 1300, 300, 2500, 90000, 12000, 6000),
            new Profession("Программист", 7000, 1400, 1000, 300, 200, 1500, 350, 3000, 100000, 15000, 7000),
            new Profession("Врач", 10000, 2000, 1600, 400, 300, 2000, 500, 4000, 160000, 20000, 10000),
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

    int loanPayment() {
        return loan / 10;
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
