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
        Region r = Region.current;
        return (v < 0 ? "−" : "") + r.prefix + NumberFormat.getIntegerInstance(r.locale).format(Math.abs(v)) + r.suffix;
    }

    /** A price that may have a fraction, such as the average paid for a share. */
    static String price(double v) {
        if (v >= 100 || Math.abs(v - Math.round(v)) < 0.005) return money(Math.round(v));
        Region r = Region.current;
        NumberFormat f = NumberFormat.getNumberInstance(r.locale);
        f.setMaximumFractionDigits(2);
        return r.prefix + f.format(v) + r.suffix;
    }

    /** Even monthly payments that pay this off in so many months. */
    static int even(int owed, double rate, int months) {
        if (owed <= 0) return 0;
        months = Math.max(1, months);
        double r = rate / 12;
        return (int) Math.ceil(r == 0 ? (double) owed / months : owed * r / (1 - Math.pow(1 + r, -months)));
    }

    /** What is owed after a payment, with this many months still to go. */
    static int owedAfter(int owed, double rate, int paid, int monthsLeft) {
        return monthsLeft <= 0 ? 0 : Math.max(0, owed - Math.max(0, paid - (int) Math.round(owed * rate / 12)));
    }

    /** Months as years and months, in Russian: "2 года 3 мес." */
    static String period(int months) {
        int y = months / 12, m = months % 12;
        String years = y % 10 == 1 && y % 100 != 11 ? "год" : y % 10 >= 2 && y % 10 <= 4 && (y % 100 < 10 || y % 100 >= 20) ? "года" : "лет";
        if (y == 0) return m + " мес.";
        return y + " " + years + (m > 0 ? " " + m + " мес." : "");
    }

    static String signed(long v) {
        return (v >= 0 ? "+" : "−") + money(Math.abs(v));
    }

    /** Rounds a scaled amount to 2 significant digits, so prices look like prices. */
    static int nice(double v) {
        if (Math.abs(v) < 100) return (int) Math.round(v);
        double step = Math.pow(10, Math.floor(Math.log10(Math.abs(v))) - 1);
        return (int) (Math.round(v / step) * step);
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

}

/** Jobs a person describes with their own salary: costs and debts follow the job of this region nearest in pay. */
final class OwnJob {
    private OwnJob() {
    }

    static Profession make(Region r, String name, int salary) {
        Profession t = r.jobs[0];
        for (Profession j : r.jobs) if (Math.abs(j.salary - salary) < Math.abs(t.salary - salary)) t = j;
        double k = salary / (double) t.salary;
        String title = name == null || name.trim().isEmpty() ? "Своя профессия" : name.trim();
        return new Profession(title, salary, s(t.tax, k), s(t.home, k), s(t.car, k), s(t.card, k), s(t.other, k), s(t.child, k),
                s(t.savings, k), s(t.homeDebt, k), s(t.carDebt, k), s(t.cardDebt, k));
    }

    private static int s(int v, double k) {
        return v == 0 ? 0 : Model.nice(v * k);
    }
}

/**
 * A country: its money, the jobs with their monthly numbers, the bank loan, and a scale for the cards.
 * The cards are written in US dollars; scale turns them into this money at a level that fits these wages.
 */
final class Region {
    final String name, flag, intro, cardName;
    final int loanStep; // bank loans are taken and paid back in round steps of this
    int loanMax; // the most a bank lends to one person, all loans together; 0: no limit
    DepositKind[] deposits = {}; // what the banks pay for savings
    // The debts a job starts with: the home loan, the car loan, the card. Each has a rate and a term, and is paid off when the term ends.
    double[] debtRates = {0.07, 0.07, 0.07};
    int[] debtMonths = {120, 60, 12};
    int loanMonths;

    Region debts(double home, int homeYears, double car, int carYears, double card, int cardMonths) {
        debtRates = new double[]{home, car, card};
        debtMonths = new int[]{homeYears * 12, carYears * 12, cardMonths};
        return this;
    }

    /** The months in which a plain bank loan is paid off. */
    int loanTerm() {
        return Real.on && realRate > 0 ? realMonths : loanMonths;
    }

    boolean yearly; // the real mode: wages, prices and rents rise once a year, by these shares
    double wages, prices, rents;
    double taxOnInterest; // tax on deposit interest above a yearly sum; below 0: at the player's own rate
    int taxFree;
    double maxPayments, rentCounts; // homes: loan payments may take this share of the income, in which this share of the new rent counts; 0: the month must not end below 0
    double realRate; // the real mode's rate of a plain bank loan, over realMonths, up to realMax
    int realMonths, realMax;

    double rate() {
        return Real.on && realRate > 0 ? realRate : loanRate;
    }

    double payShare() {
        if (!Real.on || realRate <= 0) return loanPay;
        double r = realRate / 12;
        return r / (1 - Math.pow(1 + r, -realMonths));
    }

    int max() {
        return Real.on && realMax > 0 ? realMax : loanMax;
    }

    Region plainLoan(double rate, int months, int max) {
        realRate = rate;
        realMonths = months;
        realMax = max;
        return this;
    }

    Region interestTax(double rate, int free) {
        taxOnInterest = rate;
        taxFree = free;
        return this;
    }

    Region homeRule(double payments, double rent) {
        maxPayments = payments;
        rentCounts = rent;
        return this;
    }

    Region deposits(DepositKind... kinds) {
        deposits = kinds;
        return this;
    }

    Region yearly(double wages, double prices, double rents) {
        yearly = true;
        this.wages = wages;
        this.prices = prices;
        this.rents = rents;
        return this;
    }

    boolean ownDown; // a home loan only if the first payment is the buyer's own cash, never borrowed

    Region limit(int max) {
        loanMax = max;
        return this;
    }

    Region ownDown() {
        ownDown = true;
        return this;
    }
    final String prefix, suffix;
    final Locale locale;
    final double scale, loanRate, loanPay; // loanRate a year; loanPay a month, of the debt left
    final Profession[] jobs;

    Region(String flag, String name, String prefix, String suffix, Locale locale, double scale, double loanRate, int loanMonths, int loanStep, String cardName, String intro, Profession... jobs) {
        this.flag = flag;
        this.name = name;
        this.loanStep = loanStep;
        this.prefix = prefix;
        this.suffix = suffix;
        this.locale = locale;
        this.scale = scale;
        this.loanRate = loanRate;
        this.loanMonths = loanMonths;
        double r = loanRate / 12;
        this.loanPay = r / (1 - Math.pow(1 + r, -loanMonths));
        this.cardName = cardName;
        this.intro = intro;
        this.jobs = jobs;
    }

    static final Region[] ALL = {
            // Monthly US dollars, late 2026. Salaries: BLS medians, May 2025. Tax: federal, state and payroll together.
            // Home: a 30-year mortgage at 7.15% (Freddie Mac, Dec 2026). Car: 60 months at 7.5%. Credit card: 22% APR, about 3% a month as the minimum.
            new Region("🇺🇸", "США", "$", "", Locale.US, 1, 0.12, 60, 1000, "Кредитная карта",
                    "США, конец 2026: зарплаты по данным BLS (май 2025), ипотека 7,15% (Freddie Mac), автокредит 7,5%, кредитная карта 22%, кредит банка 12% годовых.",
                    //            name            salary  tax  home  car  card other child savings homeDebt carDebt cardDebt
                    new Profession("Учитель",        5330, 1170, 1620, 500, 180, 1400, 350,  4000, 240000, 25000,  6000),
                    new Profession("Дальнобойщик",   4890, 1030, 1490, 700, 150, 1300, 350,  3000, 220000, 35000,  5000),
                    new Profession("Медсестра",      8130, 1950, 2030, 600, 210, 1800, 450,  6000, 300000, 30000,  7000),
                    new Profession("Инженер",        8680, 2260, 2570, 700, 240, 1900, 500, 10000, 380000, 35000,  8000),
                    new Profession("Программист",   11330, 3170, 3380, 800, 300, 2400, 550, 15000, 500000, 40000, 10000),
                    new Profession("Врач",          20350, 6510, 5400, 1200, 450, 3500, 650, 20000, 800000, 60000, 15000))
                    // Dec 2026: top 1-year CD about 5%, savings accounts about 4%; interest is taxed as wages. Pay +3.0% (BLS, Nov), prices +3.7% (Sep).
                    .deposits(new DepositKind("Лучший CD, 12 месяцев", 0.05, 12, 1000), new DepositKind("Сберегательный счёт, без срока", 0.04, 1, 100))
                    .debts(0.0715, 30, 0.075, 5, 0.22, 52).interestTax(-1, 0).yearly(0.03, 0.037, 0.03).homeRule(0.5, 0.75).plainLoan(0.119, 60, 100000),
            // Monthly roubles, late 2026. Wages: Rosstat and job sites. Income tax (НДФЛ) 13%.
            // Home: a family mortgage at 6% for 30 years. Car: about 10% for 5 years. Card: about 5% of the debt a month.
            new Region("🇷🇺", "Россия", "", " ₽", new Locale("ru"), 15, 0.22, 60, 10000, "Кредитная карта",
                    "Россия, конец 2026: ключевая ставка ЦБ 14%, рыночная ипотека около 18%, у героев семейная ипотека 6%, автокредит около 10%, НДФЛ 13%. Кредит банка в игре 22% годовых (оценка).",
                    new Profession("Учитель",        63100,  8200, 21000, 10600, 3000, 14000,  7000,  40000, 3500000,  500000,  60000),
                    new Profession("Медсестра",      55000,  7150, 18000,     0, 2500, 22000,  7000,  30000, 3000000,       0,  50000),
                    new Profession("Дальнобойщик",  110000, 14300, 27000, 21200, 4000, 33000,  9000,  60000, 4500000, 1000000,  80000),
                    new Profession("Инженер",       100000, 13000, 30000, 15900, 4000, 27000,  9000,  80000, 5000000,  750000,  80000),
                    new Profession("Врач",          122000, 15860, 36000, 15900, 5000, 36000, 10000, 100000, 6000000,  750000, 100000),
                    new Profession("Программист",   145000, 18850, 42000, 21200, 5000, 42000, 11000, 150000, 7000000, 1000000, 100000))
                    // Dec 2026: the top 10 banks pay 12.85-13% (Bank of Russia), single offers up to 14.2%; tax 13% above 160 000 a year.
                    // Cash loans cost 29.5% all in (Finuslugi). Forecast for 2027: pay +7.6%, prices +4.6%.
                    .deposits(new DepositKind("Лучшее предложение, 12 месяцев", 0.142, 12, 50000), new DepositKind("10 крупнейших банков, 6 месяцев", 0.13, 6, 10000),
                            new DepositKind("10 крупнейших банков, 12 месяцев", 0.1285, 12, 10000))
                    .debts(0.06, 30, 0.0993, 5, 0.295, 28).interestTax(0.13, 160000).yearly(0.076, 0.046, 0.046).homeRule(0.8, 0.75).plainLoan(0.295, 60, 5000000),
            // Monthly manats, 2026. Wages start at about 3000 TMT; income tax 10%. Banks: a home loan is up to 70% of the price for 10 years
            // at 7%, other loans at most 7% a year. Rent: about 4000 TMT for 1 room, 6000 for 2; a flat costs from about 800 000 TMT.
            // The heroes pay off what is left of a home loan at 7% over 10 years; a car loan at 7% over 5 years; gadgets over 12 months.
            new Region("🇹🇲", "Туркменистан", "", " TMT", new Locale("ru"), 1, 0.07, 60, 1000, "Рассрочка за технику",
                    "Туркменистан, 2026: зарплаты от 3 000 TMT, налог 10%, вклады — до 10% в год, ипотека — до 70% цены на 10 лет под 7%, кредит банка — до 100 000 TMT на 5 лет под 7% годовых. Ипотеку дают, только если первый взнос (30%) — ваши наличные, не в долг. Квартиры стоят от 800 000 TMT, аренда 1-комнатной около 4 000 TMT, 2-комнатной около 6 000 TMT. В игре сделки — выгодные предложения ниже рынка: по рыночной цене квартира с ипотекой приносит убыток.",
                    //            name           salary tax  home  car  tech other child savings homeDebt carDebt techDebt
                    new Profession("Учитель",        3000, 300,  700,   0, 250, 1300, 300,  5000,  60000,     0, 3000),
                    new Profession("Медсестра",      3000, 300,  580,   0, 250, 1400, 300,  5000,  50000,     0, 3000),
                    new Profession("Водитель",       4000, 400,  700, 790, 250, 1400, 300,  6000,  60000, 40000, 3000),
                    new Profession("Врач",           4500, 450,  930, 600, 330, 1600, 350,  8000,  80000, 30000, 4000),
                    new Profession("Инженер",        6000, 600, 1390, 790, 330, 2000, 400, 12000, 120000, 40000, 4000),
                    new Profession("Программист",    8000, 800, 2320, 990, 500, 2400, 450, 15000, 200000, 50000, 6000)).limit(100000).ownDown().yearly(0.10, 0.06, 0.06).homeRule(0.8, 0).debts(0.07, 10, 0.07, 5, 0, 12)
                    // Rates from the banks' own pages and the press, 2025-2026. They change: a bank must confirm them.
                    .deposits(new DepositKind("Сенагат, 12 месяцев", 0.10, 12, 2000),
                            new DepositKind("Банк «Туркменистан», 12 месяцев", 0.09, 12, 200),
                            new DepositKind("Банк «Туркменистан», 9 месяцев", 0.07, 9, 200),
                            new DepositKind("Банк «Туркменистан», 6 месяцев", 0.05, 6, 200)),
            // Monthly euros, Germany as the example, late 2026. Gross wages from salary surveys; tax and social insurance about 35%.
            // Home: about 4.1% (10-year fixed). Car: about 6% for 5 years. Overdraft (Dispo) on the account.
            new Region("🇪🇺", "Европа (Германия)", "", " €", Locale.GERMANY, 0.9, 0.07, 36, 1000, "Овердрафт",
                    "Европа (Германия), конец 2026: ипотека около 4,1% на 10 лет, налоги и соцвзносы около 35% зарплаты. Кредит банка в игре 7% годовых (оценка).",
                    new Profession("Дальнобойщик",   3300, 1080,  850, 290,  90,  760, 250,  4000, 175000, 15000, 3000),
                    new Profession("Медсестра",      3900, 1330, 1060, 290,  90,  850, 250,  6000, 220000, 15000, 3000),
                    new Profession("Учитель",        4300, 1500, 1210, 390,  90,  760, 300,  8000, 250000, 20000, 3000),
                    new Profession("Инженер",        5500, 2000, 1450, 480, 120,  900, 300, 15000, 300000, 25000, 4000),
                    new Profession("Программист",    6000, 2250, 1690, 480, 120,  900, 300, 20000, 350000, 25000, 4000),
                    new Profession("Врач",           7300, 2900, 1930, 580, 150, 1000, 350, 25000, 400000, 30000, 5000))
                    // Dec 2026: 12-month deposits up to 3.9%, 3.5% with German insurance; tax 26.375% above 1000 a year. Consumer loans 7.7% (Bundesbank).
                    // Pay +4.3% (Q3), prices +2.6% (Nov), rents +2.2%.
                    .deposits(new DepositKind("Festgeld, банк ЕС, 12 месяцев", 0.039, 12, 1000), new DepositKind("Festgeld, немецкий банк, 12 месяцев", 0.035, 12, 1000))
                    .debts(0.041, 30, 0.06, 5, 0.12, 41).interestTax(0.26375, 1000).yearly(0.043, 0.026, 0.022).homeRule(0, 0.75).plainLoan(0.077, 60, 75000),
    };

    static Region current = ALL[0];

    int amount(double dollars) {
        return Model.nice(dollars * scale);
    }
}

/** A bank deposit on offer: the yearly rate, the term in months and the least sum. */
final class DepositKind {
    final String name;
    final double rate;
    final int term, min;

    DepositKind(String name, double rate, int term, int min) {
        this.name = name;
        this.rate = rate;
        this.term = term;
        this.min = min;
    }
}

/** Money in a deposit. Interest comes each month; the term starts anew when it ends. Taken out inside a term, the interest of that term is lost. */
final class Deposit {
    final DepositKind kind;
    final int amount;
    int months;

    Deposit(DepositKind kind, int amount, int months) {
        this.kind = kind;
        this.amount = amount;
        this.months = months;
    }

    int interest() {
        return (int) (amount * kind.rate / 12);
    }

    int penalty() {
        return interest() * (months % kind.term);
    }

    int monthsToFree() {
        return months % kind.term == 0 ? 0 : kind.term - months % kind.term;
    }
}

/**
 * Something a player owns that brings money each month. In the real mode its loan is a real one: a rate, the months left,
 * and maybe a grace time with interest only. Each payday pays it down, and when it is paid off the whole income stays.
 */
final class Asset {
    final String name, kind;
    final int cost, down;
    int mortgage;
    int cf;
    double rate; // 0: no such loan (bought for cash, or the normal mode, where cf stands still)
    int net, monthsLeft, grace; // net: the income before the loan payment

    /** The payment this month if this much is owed. */
    int payAt(int owed) {
        if (rate <= 0 || owed <= 0) return 0;
        return grace > 0 ? (int) Math.ceil(owed * rate / 12) : even(owed, monthsLeft);
    }

    private int even(int owed, int months) {
        double r = rate / 12;
        return (int) Math.ceil(owed * r / (1 - Math.pow(1 + r, -Math.max(1, months))));
    }

    int pay() {
        return payAt(mortgage);
    }

    /** The income once the grace time is over. */
    int steady() {
        return rate > 0 && grace > 0 && mortgage > 0 ? net - even(mortgage, Math.max(1, monthsLeft - grace)) : cf;
    }

    /** The normal mode, and saves from before loans had terms: the loan of this country for a home or a business, with the income as it stands. */
    void plainLoan() {
        Real.Params p = Real.params();
        boolean biz = Cards.BIZ.equals(kind) || Cards.HOTEL.equals(kind);
        rate = biz ? p.bizRate : p.mortRate;
        monthsLeft = biz ? 120 : p.mortYears * 12;
        grace = 0;
        net = cf + pay();
    }

    void refresh() {
        if (rate > 0) cf = net - pay();
    }

    void earnMore(int more) {
        net += more;
        cf += more;
    }

    /** A month's payment was made: the part above the interest lowers the debt. */
    void month() {
        if (rate <= 0 || mortgage <= 0) return;
        if (grace > 0) grace--;
        else mortgage -= pay() - (int) Math.round(mortgage * rate / 12);
        monthsLeft--;
        if (mortgage < 0 || monthsLeft <= 0) mortgage = 0;
        refresh();
    }

    Asset(String name, String kind, int cost, int down, int mortgage, int cf) {
        this.name = name;
        this.kind = kind;
        this.cost = cost;
        this.down = down;
        this.mortgage = mortgage;
        this.cf = cf;
        this.net = cf;
    }

    Asset(Card c) {
        this(c, false);
    }

    /** Bought for cash: no mortgage, and the whole income of the card. */
    Asset(Card c, boolean forCash) {
        name = c.title;
        kind = c.kind;
        cost = c.cost;
        down = forCash ? c.cost : c.down;
        mortgage = forCash ? 0 : c.offer != null ? c.offer.loan : c.cost - c.down;
        cf = forCash ? c.cashCf : c.cf;
        net = forCash || c.offer != null ? c.cashCf : c.cf;
        if (!forCash && c.offer != null) {
            rate = c.offer.rate;
            monthsLeft = c.offer.years * 12;
            grace = c.offer.grace;
            refresh();
        } else if (!forCash && c.cost > c.down) {
            plainLoan();
        }
    }
}

final class Player {
    final String name;
    final boolean bot;
    final int color;
    final Profession job;
    int cash, children, loan, pos, skip, charity;
    int raise, extra; // the real mode: a raise on the salary, and costs added by inflation
    int months; // paydays so far: each is a month of the player's life
    int stop; // months for which the bank holds back the interest on deposits
    boolean softUsed; // the state's 1% home loan is given once
    final List<Deposit> deposits = new ArrayList<Deposit>();
    int target; // after a win the game may go on: the passive income to reach in the next stage
    final List<String> spent = new ArrayList<String>(); // the last costs that came by surprise, newest last
    // What is left of the home loan, the car loan and the card debt, and the months until each is paid off.
    // Paying part of one early lowers its monthly payment; the term stays.
    final int[] left = new int[3], term = new int[3];
    int loanLeft; // the months until the bank loan is paid off
    final List<Asset> assets = new ArrayList<Asset>();
    final Map<String, int[]> stocks = new HashMap<String, int[]>(); // ticker: {shares, total paid}

    Player(String name, boolean bot, int color, Profession job) {
        this.name = name;
        this.bot = bot;
        this.color = color;
        this.job = job;
        this.cash = job.savings;
        left[0] = job.homeDebt;
        left[1] = job.carDebt;
        left[2] = job.cardDebt;
        for (int i = 0; i < 3; i++) term[i] = Region.current.debtMonths[i];
    }

    int fullDebt(int i) {
        return i == 0 ? job.homeDebt : i == 1 ? job.carDebt : job.cardDebt;
    }

    /** This month's payment on debt i: even payments that end with the term. */
    int payment(int i) {
        return paymentOn(i, left[i]);
    }

    int paymentOn(int i, int owed) {
        return Model.even(owed, Region.current.debtRates[i], term[i]);
    }

    /** A month is paid on debt i. */
    void month(int i) {
        if (left[i] <= 0) return;
        left[i] = Model.owedAfter(left[i], Region.current.debtRates[i], payment(i), --term[i]);
    }

    /** Adds to the bank loan; the terms of the old and the new part are joined by their size. */
    void borrow(int sum) {
        int full = Region.current.loanTerm();
        loanLeft = loan == 0 ? full : (int) Math.ceil(((double) loan * loanLeft + (double) sum * full) / ((double) loan + sum));
        loan += sum;
    }

    int passive() {
        int sum = 0;
        for (Asset a : assets) sum += a.cf;
        sum += interest();
        if (Real.on) for (Map.Entry<String, int[]> e : stocks.entrySet()) sum += Real.dividend(e.getKey(), e.getValue()[0]);
        return sum;
    }

    /** Passive income as it will be when the grace time of all loans is over: freedom is counted from this. */
    int steady() {
        int sum = passive();
        for (Asset a : assets) sum += a.steady() - a.cf;
        return sum;
    }

    int interestBeforeTax() {
        int sum = 0;
        for (Deposit d : deposits) sum += d.interest();
        return sum;
    }

    /** The interest on all deposits a month, after tax. */
    int interest() {
        int sum = interestBeforeTax();
        Region r = Region.current;
        double share = r.taxOnInterest < 0 ? (job.salary == 0 ? 0 : (double) job.tax / job.salary) : r.taxOnInterest;
        return sum - (int) Math.round(Math.max(0, sum - r.taxFree / 12.0) * share);
    }

    /** Income as a bank sees it, before any loan is paid. */
    int gross() {
        int sum = salary() + passive();
        for (Asset a : assets) sum += a.pay();
        return sum;
    }

    /** All loan payments of a month. */
    int loanPayments() {
        int sum = payment(0) + payment(1) + payment(2) + loanPayment();
        for (Asset a : assets) sum += a.pay();
        return sum;
    }

    int dividends() {
        int sum = 0;
        if (Real.on) for (Map.Entry<String, int[]> e : stocks.entrySet()) sum += Real.dividend(e.getKey(), e.getValue()[0]);
        return sum;
    }

    int loanPayment() {
        return Model.even(loan, Region.current.rate(), loanLeft);
    }

    /** After a payday: the part of the payment above the interest lowers the debt, and at the end of the term nothing is left. */
    void amortize(int paid) {
        if (loan == 0) return;
        loan = Model.owedAfter(loan, Region.current.rate(), paid, --loanLeft);
    }

    /** The payment on a new bank loan of this size. */
    static int paymentFor(int loan) {
        return loan == 0 ? 0 : (int) Math.ceil(loan * Region.current.payShare());
    }

    int salary() {
        return job.salary + raise;
    }

    /** Tax grows with a raise, at the job's own rate. */
    int taxes() {
        return job.tax + (job.salary == 0 ? 0 : (int) Math.round(raise * (double) job.tax / job.salary));
    }

    int living() {
        return job.other + extra;
    }

    int expenses() {
        return taxes() + payment(0) + payment(1) + payment(2) + living() + children * job.child + loanPayment();
    }

    int income() {
        return salary() + passive();
    }

    int cashflow() {
        return income() - expenses();
    }

    /** What the player owns less what the player owes: cash, the equity of assets, stocks at their cost, less loans and debts. */
    long worth() {
        long w = cash - (long) loan - left[0] - left[1] - left[2];
        for (Asset a : assets) w += a.cost - a.mortgage;
        for (int[] h : stocks.values()) w += h[1];
        for (Deposit d : deposits) w += d.amount;
        return w;
    }

    /** Free when the money that comes in by itself pays for all costs. */
    boolean free() {
        return steady() > expenses();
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
    static final int ASSET = 0, STOCK = 1, SPLIT = 2, SELL = 3, BONUS = 4, DAMAGE = 5, EXPENSE = 6, LIFE = 7;
    int life; // which life event, for LIFE cards

    static Card life(int code, String title, String text) {
        Card c = new Card();
        c.type = LIFE;
        c.life = code;
        c.title = title;
        c.text = text;
        return c;
    }

    int type;
    String title, text, kind, ticker;
    int cost, down, cf, price, amount, base; // base: the price in dollars, for the bots' rules on stocks
    boolean choice; // the real mode: may be bought with a mortgage (cf) or for cash (cashCf)
    int cashCf, rent; // rent: the real mode, the rent a month before costs
    double mult;
    boolean reverse;
    boolean favoured; // a business the state helps with a cheaper loan
    boolean newHome; // a new building, for which the state's 1% home loan is given
    int fee; // tax, notary and agent on a purchase, always from the buyer's own cash
    Real.Offer offer; // the loan this card is bought with, see with()

    /** This card, bought with that loan: its first payment and what is left a month. */
    Card with(Real.Offer o) {
        Card c = new Card();
        c.type = type;
        c.title = title;
        c.text = text;
        c.kind = kind;
        c.cost = cost;
        c.cashCf = cashCf;
        c.rent = rent;
        c.choice = choice;
        c.newHome = newHome;
        c.favoured = favoured;
        c.offer = o;
        c.fee = fee;
        c.down = cost - o.loan + fee;
        c.cf = cashCf - o.pay();
        return c;
    }

    /** This card in the money of a region. Stock prices scale by whole steps so they stay small round numbers. */
    Card in(Region r) {
        Card c = new Card();
        c.type = type;
        c.title = title;
        c.text = text;
        c.kind = kind;
        c.ticker = ticker;
        c.mult = mult;
        c.reverse = reverse;
        c.choice = choice;
        c.cashCf = r.amount(cashCf);
        c.cost = r.amount(cost);
        c.down = r.amount(down);
        c.cf = r.amount(cf);
        c.amount = r.amount(amount);
        c.base = price;
        c.price = type == STOCK ? (int) Math.max(1, Math.round(price * Math.max(1, Math.round(r.scale)))) : r.amount(price);
        if (c.text != null) c.text = c.text.replace("+$" + cf, "+" + Model.money(c.cf)).replace("+$" + amount, "+" + Model.money(c.amount));
        return c;
    }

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

    /** Cards already in the money of the region. */
    Deck(List<Card> cards, Random rnd) {
        this.cards = new ArrayList<Card>(cards);
        this.rnd = rnd;
        Collections.shuffle(this.cards, rnd);
    }

    Deck(List<Card> cards, Region region, Random rnd) {
        this.cards = new ArrayList<Card>();
        for (Card c : cards) this.cards.add(c.in(region));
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
