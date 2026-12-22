package tm.baylyk;

import java.util.ArrayList;
import java.util.List;

/**
 * The hard mode: real prices, real rents and real mortgage terms of each country. A home bought with a mortgage often
 * loses money each month, as it does in life; bought for cash it brings the rent. Businesses bring what such a business
 * may earn. The numbers are rounded estimates from listings and bank terms, late 2026.
 */
final class Real {
    private Real() {
    }

    /** True for the hard mode with real prices. Set before a Game is made. */
    static boolean on;

    static final class Estate {
        final String title, kind, text;
        final long price;
        final int rent; // a month, before costs

        Estate(String title, String kind, long price, int rent, String text) {
            this.title = title;
            this.kind = kind;
            this.price = price;
            this.rent = rent;
            this.text = text;
        }
    }

    /** A loan for a home or a business: how much, the rate, the years, and the first months with interest only. */
    static final class Offer {
        final String name;
        final int loan, years, grace;
        final double rate;

        Offer(String name, int loan, double rate, int years, int grace) {
            this.name = name;
            this.loan = loan;
            this.rate = rate;
            this.years = years;
            this.grace = grace;
        }

        int pay() {
            return grace > 0 ? (int) Math.ceil(loan * rate / 12) : payAfter();
        }

        /** The payment after the grace time. */
        int payAfter() {
            double r = rate / 12;
            return (int) Math.ceil(loan * r / (1 - Math.pow(1 + r, -(years * 12 - grace))));
        }

        String terms() {
            return percent(rate) + ", " + years + " лет";
        }
    }

    // Turkmenistan: 500 lowest wages (1410 TMT) for a starting entrepreneur at 5% for 7 years, the first 2 with interest only
    // (decree 2269 of 2021); a home loan of Rysgal, up to 1 000 000 TMT for 15 years at 6%; the state home loan for new
    // buildings, 1% for 30 years, 5 of them with interest only, up to 90% of the price (as in Arkadag).
    static final int STARTER_MAX = 705000, RYSGAL_MAX = 1000000;

    static boolean in(int region) {
        return Region.ALL[region] == Region.current;
    }

    static final int USA = 0, RUSSIA = 1, TURKMENISTAN = 2, GERMANY = 3;

    static boolean turkmen() {
        return in(TURKMENISTAN);
    }

    // USA: SBA 7(a), at most 5 000 000 for 10 years with 10% own money; the rate caps of Dec 2026 fall with the size of the loan.
    static double sbaRate(int loan) {
        return loan <= 50000 ? 0.1375 : loan <= 250000 ? 0.1325 : loan <= 350000 ? 0.1175 : 0.1025;
    }

    // Germany: KfW StartGeld, up to 200 000 for 10 years, 2 of them with interest only, no own money needed; about 5.5% in autumn 2026.
    static final int STARTGELD_MAX = 200000;

    // Russia: the family home loan since Oct 2026 outside the two capitals: the rate and the limit go by the number of children.
    static final double[] FAMILY_RATE = {0, 0.10, 0.08, 0.06};
    static final int[] FAMILY_MAX = {0, 6000000, 8000000, 10000000};

    /** The loans this player may ask for on this card. */
    static List<Offer> offers(Player p, Card c) {
        List<Offer> l = new ArrayList<Offer>();
        Params r = params();
        int usual = c.cost - c.down;
        if (Cards.BIZ.equals(c.kind)) {
            int owed = 0;
            for (Asset a : p.assets) if (Cards.BIZ.equals(a.kind)) owed += a.mortgage;
            if (in(USA)) {
                int loan = c.cost / 10 * 9;
                if ((long) owed + loan <= 5000000) l.add(new Offer("Кредит SBA, взнос 10%", loan, sbaRate(loan), 10, 0));
            } else if (in(GERMANY) && (long) owed + c.cost <= STARTGELD_MAX) {
                l.add(new Offer("KfW StartGeld 5,5%", c.cost, 0.055, 10, 24));
            } else if (in(RUSSIA) && c.favoured && usual >= 500000) {
                l.add(new Offer("Льготный кредит МСП", usual, 0.105, 10, 0));
            } else if (turkmen() && owed + usual <= STARTER_MAX) {
                l.add(new Offer("Кредит предпринимателя 5%", usual, 0.05, 7, 24));
            }
            if (l.isEmpty()) l.add(new Offer("Кредит на бизнес " + percent(r.bizRate), usual, r.bizRate, 10, 0));
            return l;
        }
        if (turkmen() && c.newHome && !p.softUsed) l.add(new Offer("Льготная ипотека 1%", c.cost / 10 * 9, 0.01, 30, 60));
        if (in(RUSSIA) && c.newHome && !p.softUsed && p.children > 0) {
            int k = Math.min(3, p.children);
            l.add(new Offer("Семейная ипотека " + percent(FAMILY_RATE[k]), Math.min(usual, FAMILY_MAX[k]), FAMILY_RATE[k], 30, 0));
        }
        if (turkmen() && usual <= RYSGAL_MAX) l.add(new Offer("Ипотека 6%, Рысгал", usual, 0.06, 15, 0));
        l.add(new Offer("Ипотека " + percent(r.mortRate), usual, r.mortRate, r.mortYears, 0));
        if (in(USA)) l.add(new Offer("Ипотека 7,05%, 15 лет", usual, 0.0705, 15, 0)); // the 15-year rate, 6.55%, and half a point for a rental
        return l;
    }

    static String percent(double rate) {
        return String.valueOf(Math.round(rate * 10000) / 100.0).replaceAll("\\.0$", "").replace('.', ',') + "%";
    }

    static final class Params {
        final double priceLevel, mortRate, downShare, upkeep, bizRate;
        final int mortYears;
        final String terms;
        final Estate[] small, big;

        Params(double priceLevel, double mortRate, int mortYears, double downShare, double upkeep, double bizRate, String terms, Estate[] small, Estate[] big) {
            this.priceLevel = priceLevel;
            this.mortRate = mortRate;
            this.mortYears = mortYears;
            this.downShare = downShare;
            this.upkeep = upkeep;
            this.bizRate = bizRate;
            this.terms = terms;
            this.small = small;
            this.big = big;
        }
    }

    // In the order of Region.ALL: USA, Russia, Turkmenistan, Europe.
    static final Params[] ALL = {
            new Params(1, 0.0765, 30, 0.25, 0.30, 0.105,
                    "вклад до 5% в год, проценты облагаются налогом; ипотека на жильё для сдачи 7,65% на 30 лет или 7,05% на 15 лет, взнос 25% своими деньгами; платежи не больше 50% дохода; кредит SBA на бизнес с взносом 10%, 10,25–13,75%; кредит без залога 11,9%; налоги, страховка и ремонт — около 30% аренды",
                    new Estate[]{
                            new Estate("Квартира-студия", Cards.FLAT, 220000, 1600, "Небольшая квартира в спальном районе."),
                            new Estate("2-комнатная квартира", Cards.FLAT, 300000, 2100, "Квартира рядом с колледжем, её всегда снимают."),
                            new Estate("Дом 3 спальни", Cards.HOUSE, 380000, 2500, "Дом в спокойном районе, семья готова снять."),
                            new Estate("Бокс для хранения", Cards.GARAGE, 15000, 150, "Люди платят, чтобы хранить вещи."),
                            new Estate("Участок земли", Cards.LAND, 60000, 0, "Земля дохода не приносит, но может подорожать.")},
                    new Estate[]{
                            new Estate("Дуплекс", Cards.HOUSE, 520000, 3800, "Дом на две семьи, обе половины сданы."),
                            new Estate("Дом на 4 квартиры", Cards.BLOCK, 900000, 6800, "Четыре квартиры с отдельными входами."),
                            new Estate("Дом на 6 квартир", Cards.BLOCK, 1350000, 10200, "Все квартиры сданы.")}),
            new Params(15, 0.184, 20, 0.20, 0.15, 0.22,
                    "вклад до 14,2% в год; рыночная ипотека 18,4% на 20 лет, взнос 20% своими деньгами; семейная ипотека на новостройку один раз и только с детьми: 10%, 8% или 6% за одного, двух или трёх; кредит на бизнес 22%, льготный для производства и гостиниц 10,5%; кредит наличными 29,5%; коммуналка и ремонт — около 15% аренды",
                    new Estate[]{
                            new Estate("1-комнатная квартира", Cards.FLAT, 6000000, 30000, "Квартира в большом городе, недалеко от метро."),
                            new Estate("2-комнатная квартира", Cards.FLAT, 8500000, 40000, "Квартира в новом доме, есть арендаторы."),
                            new Estate("Дом в пригороде", Cards.HOUSE, 10000000, 45000, "Дом с участком, семья хочет снять надолго."),
                            new Estate("Гараж", Cards.GARAGE, 600000, 5000, "Кирпичный гараж в кооперативе."),
                            new Estate("Участок", Cards.LAND, 1000000, 0, "Земля дохода не приносит, но может подорожать.")},
                    new Estate[]{
                            new Estate("Квартира в столице", Cards.FLAT, 18000000, 75000, "Престижный район, дорогая аренда."),
                            new Estate("Дом на 4 семьи", Cards.BLOCK, 30000000, 160000, "Четыре квартиры, все сданы."),
                            new Estate("Доходный дом на 6 квартир", Cards.BLOCK, 45000000, 240000, "Все квартиры сданы.")}),
            new Params(0.6, 0.07, 10, 0.30, 0.10, 0.07,
                    "вклад до 10% в год; ипотека 7% на 10 лет или 6% на 15 лет, взнос 30% своими деньгами; льготная 1% на 30 лет — один раз и только новостройка; предпринимателю 5% на 7 лет, до 705 000 TMT; коммуналка и ремонт — около 10% аренды",
                    new Estate[]{
                            new Estate("1-комнатная квартира", Cards.FLAT, 800000, 4000, "Квартира в Ашхабаде, рядом школа и рынок."),
                            new Estate("2-комнатная квартира", Cards.FLAT, 1100000, 6000, "Квартира в новом доме, арендаторы уже есть."),
                            new Estate("Дом с участком", Cards.HOUSE, 1500000, 7000, "Дом с двором, семья хочет снять надолго."),
                            new Estate("Гараж", Cards.GARAGE, 60000, 400, "Гараж рядом с домами, сосед ищет, где ставить машину."),
                            new Estate("Участок под дом", Cards.LAND, 150000, 0, "Земля дохода не приносит, но может подорожать.")},
                    new Estate[]{
                            new Estate("3-комнатная в центре", Cards.FLAT, 2000000, 10000, "Большая квартира в центре, дорогая аренда."),
                            new Estate("Дом на 4 семьи", Cards.BLOCK, 4000000, 22000, "Четыре квартиры, все сданы."),
                            new Estate("Доходный дом на 6 квартир", Cards.BLOCK, 6000000, 33000, "Все квартиры сданы.")}),
            new Params(0.9, 0.041, 25, 0.20, 0.20, 0.07,
                    "вклад до 3,9% в год; ипотека 4,1% на 25 лет, взнос 20% и ещё 10% цены на налог, нотариуса и маклера — всё своими деньгами; KfW StartGeld для бизнеса 5,5%, до 200 000 €, без своего взноса; кредит без залога 7,7%; налоги, управление и ремонт — около 20% аренды",
                    new Estate[]{
                            new Estate("1-комнатная квартира", Cards.FLAT, 220000, 850, "Квартира в большом городе."),
                            new Estate("2-комнатная квартира", Cards.FLAT, 320000, 1200, "Квартира рядом с университетом."),
                            new Estate("Дом", Cards.HOUSE, 450000, 1700, "Дом с садом в пригороде."),
                            new Estate("Гараж", Cards.GARAGE, 25000, 100, "Место в подземном гараже."),
                            new Estate("Участок", Cards.LAND, 80000, 0, "Земля дохода не приносит, но может подорожать.")},
                    new Estate[]{
                            new Estate("Квартира в центре", Cards.FLAT, 600000, 2000, "Престижный район, дорогая аренда."),
                            new Estate("Дом на 4 семьи", Cards.BLOCK, 1100000, 4200, "Четыре квартиры, все сданы."),
                            new Estate("Дом на 6 квартир", Cards.BLOCK, 1600000, 6300, "Все квартиры сданы.")}),
    };

    static Params params() {
        for (int i = 0; i < Region.ALL.length; i++) if (Region.ALL[i] == Region.current) return ALL[i];
        return ALL[0];
    }

    /** A month's payment on a loan paid off evenly over the years. */
    static int pmt(double principal, double annualRate, int years) {
        double r = annualRate / 12;
        int n = years * 12;
        return (int) Math.ceil(principal * r / (1 - Math.pow(1 + r, -n)));
    }

    /** A home: bought with a mortgage (the payment comes off the rent) or for cash (all the rent, less costs). */
    static Card estate(Params p, Estate e) {
        Card c = new Card();
        c.type = Card.ASSET;
        c.title = e.title;
        c.kind = e.kind;
        c.text = e.text + (e.rent > 0 ? " Аренда " + Model.money(e.rent) + " в месяц." : "");
        c.cost = (int) e.price;
        int net = (int) Math.round(e.rent * (1 - p.upkeep));
        if (e.rent == 0) {
            c.down = c.cost;
            c.cf = 0;
            return c;
        }
        c.down = Model.nice(e.price * p.downShare);
        if (in(GERMANY)) c.fee = Model.nice(e.price * 0.10); // property tax, notary, land register, agent: 9-13% together
        c.cf = net - pmt(c.cost - c.down, p.mortRate, p.mortYears);
        c.cashCf = net;
        c.rent = e.rent;
        c.choice = true;
        return c;
    }

    /** A business, priced in dollars and turned into this money at the level of local wages (priceLevel). With financed, 70% may come from a bank loan. */
    static Card business(Params p, String title, double usd, double usdProfit, boolean financed, String text) {
        Card c = new Card();
        c.type = Card.ASSET;
        c.title = title;
        c.kind = Cards.BIZ;
        c.favoured = title.equals("Пекарня") || title.equals("Тепличная ферма") || title.startsWith("Мотель"); // production, farming, tourism
        c.text = text;
        c.cost = Model.nice(usd * p.priceLevel);
        int profit = Model.nice(usdProfit * p.priceLevel);
        if (!financed) {
            c.down = c.cost;
            c.cf = profit;
            return c;
        }
        c.down = Model.nice(c.cost * 0.3);
        c.cf = profit - pmt(c.cost - c.down, p.bizRate, 10);
        c.cashCf = profit;
        c.choice = true;
        return c;
    }

    static List<Card> small() {
        Params p = params();
        List<Card> list = new ArrayList<Card>();
        for (Estate e : p.small) list.add(estate(p, e));
        if (in(RUSSIA)) {
            Card c = estate(p, new Estate("1-комнатная в новостройке", Cards.FLAT, 6500000, 32000, "Новый дом в большом городе. Семье с детьми дают семейную ипотеку, один раз; в жизни льготная ставка действует 15 лет."));
            c.newHome = true;
            list.add(c);
        }
        if (turkmen()) {
            Card c = estate(p, new Estate("1-комнатная в новостройке, Аркадаг", Cards.FLAT, 800000, 3500, "Новый дом. Для таких квартир есть льготная ипотека под 1%, но только один раз. Можно ли сдавать такое жильё, в жизни уточняйте в банке."));
            c.newHome = true;
            list.add(c);
        }
        list.add(business(p, "Кофейный фургон", 60000, 1800, true, "Готовый фургон с кофемашиной у бизнес-центра."));
        list.add(business(p, "Торговые автоматы", 15000, 450, true, "Три автомата со снеками в офисах."));
        list.add(business(p, "Доля в ремонте телефонов", 25000, 700, true, "Знакомый мастер ищет партнёра."));
        list.add(business(p, "Химчистка ковров", 80000, 2200, true, "Фургон, оборудование и постоянные клиенты."));
        list.addAll(stocks());
        return list;
    }

    static List<Card> big() {
        Params p = params();
        List<Card> list = new ArrayList<Card>();
        for (Estate e : p.big) list.add(estate(p, e));
        list.add(business(p, "Автомойка", 1200000, 26000, true, "Работает без выходных, есть персонал."));
        list.add(business(p, "Кафе", 400000, 8500, true, "Популярное кафе в центре, владелец уходит на пенсию."));
        list.add(business(p, "Пекарня", 300000, 6500, true, "Свежий хлеб каждое утро, очередь с 7 утра."));
        list.add(business(p, "Тепличная ферма", 600000, 12500, true, "Овощи круглый год, сеть магазинов уже покупает."));
        list.add(business(p, "Склад под аренду", 2000000, 17000, true, "Логистическая компания арендует на 5 лет."));
        list.add(business(p, "Доля в торговом центре", 100000, 900, false, "Небольшая доля, доход приходит каждый месяц."));
        list.add(business(p, "Мотель на 12 номеров", 2500000, 50000, true, "У трассы, рядом туристические места."));
        return list;
    }

    // Real-like stocks: each company has a usual price (in dollars, turned into this money) and a dividend a year.
    static final String[] TICKERS = Cards.TICKERS;
    static final double[] BASE = {120, 60, 45, 80, 35}, YIELD = {0, 0.03, 0.05, 0.02, 0.04};
    static final double[] MOVES = {0.6, 0.75, 0.85, 0.95, 1.0, 1.05, 1.15, 1.3, 1.5};
    static final String[] NEWS = {"Плохие новости: акции упали на 40%.", "Рынок паникует: −25%.", "Слабый отчёт: −15%.", "Небольшое снижение: −5%.", "Обычная цена.",
            "Небольшой рост: +5%.", "Хороший отчёт: +15%.", "Сильный рост: +30%.", "Рекорд: +50% к обычной цене."};

    static int basePrice(int i) {
        return Math.max(1, Model.nice(BASE[i] * params().priceLevel));
    }

    /** The dividend a month on these shares, or 0. */
    static int dividend(String ticker, int shares) {
        for (int i = 0; i < TICKERS.length; i++) if (TICKERS[i].equals(ticker)) return (int) Math.round(shares * basePrice(i) * YIELD[i] / 12);
        return 0;
    }

    static List<Card> stocks() {
        List<Card> l = new ArrayList<Card>();
        for (int k = 0; k < MOVES.length; k++) {
            int i = k % TICKERS.length;
            Card c = Card.stock(TICKERS[i], Math.max(1, Model.nice(basePrice(i) * MOVES[k])),
                    NEWS[k] + (YIELD[i] > 0 ? " Дивиденды " + Math.round(YIELD[i] * 100) + "% в год от обычной цены." : " Дивидендов нет."));
            c.base = (int) Math.round(MOVES[k] * 15); // the bots buy low (about 9) and sell high (20 and more), as with the normal cards
            l.add(c);
        }
        for (int k = 0; k < 3; k++) {
            int i = (k + 2) % TICKERS.length;
            double m = new double[]{0.85, 1.0, 1.3}[k];
            Card c = Card.stock(TICKERS[i], Math.max(1, Model.nice(basePrice(i) * m)), "Цена акций изменилась." + (YIELD[i] > 0 ? " Дивиденды " + Math.round(YIELD[i] * 100) + "% в год." : ""));
            c.base = (int) Math.round(m * 15);
            l.add(c);
        }
        l.add(Card.split(TICKERS[0], false));
        return l;
    }

    // Life events of the real mode, on the cell where the normal mode has the layoff.
    static final int RAISE = 0, BONUS = 1, INFLATION = 2, VACANCY = 3, PROPERTY_TAX = 4, REFINANCE = 5, ILLNESS = 6, COURSES = 7, WEDDING = 8, TAX_BACK = 9, BANK_STOP = 10;

    static List<Card> life() {
        List<Card> l = new ArrayList<Card>();
        if (!Region.current.yearly) l.add(Card.life(RAISE, "Повышение зарплаты", "Начальник оценил вашу работу: зарплата +7%. Налог тоже вырастет."));
        l.add(Card.life(RAISE, "Новая должность", "Вас повысили: зарплата +7%."));
        l.add(Card.life(BONUS, "Премия", "Годовая премия: одна месячная зарплата."));
        if (turkmen()) l.add(Card.life(BANK_STOP, "Банк задержал проценты", "Банк на 3 месяца прекратил платить проценты по вкладам. Так уже было в конце 2024 года."));
        if (!Region.current.yearly) l.add(Card.life(INFLATION, "Инфляция", "Цены в магазинах выросли: еда, связь и транспорт дорожают на 5% навсегда."));
        if (!Region.current.yearly) l.add(Card.life(INFLATION, "Подорожала коммуналка", "Свет, газ и вода дорожают: прочие расходы +5% навсегда."));
        l.add(Card.life(VACANCY, "Арендатор съехал", "Квартира месяц стоит пустая: нет аренды за месяц."));
        l.add(Card.life(PROPERTY_TAX, "Налог на имущество", "Пришёл налог на недвижимость: 0,3% её стоимости."));
        l.add(Card.life(REFINANCE, "Банк снизил ставку", "Рефинансирование: ставка по вашим кредитам на жильё и бизнес ниже на 1%. Платежи уменьшаются."));
        l.add(Card.life(ILLNESS, "Болезнь", "Лечение и лекарства: половина месячных расходов."));
        l.add(Card.life(COURSES, "Курсы повышения квалификации", "Учёба стоит треть зарплаты, но после неё зарплата +5%."));
        l.add(Card.life(WEDDING, "Свадьба родственника", "Той, подарок и дорога: одна месячная зарплата."));
        l.add(Card.life(TAX_BACK, "Возврат налога", "Налоговый вычет: вернули половину месячного налога."));
        return l;
    }

    /** In the hard mode a buyer offers a share of what the asset cost, not a fixed sum. */
    static double marketMult(String title) {
        if (title.contains("упали") || title.contains("дешевеют")) return 0.85;
        if (title.contains("землю")) return 1.8;
        if (title.contains("бизнес")) return 1.5;
        if (title.contains("многоквартирный") || title.contains("отелей") || title.contains("бокс")) return 1.25;
        return 1.15;
    }

    static String intro() {
        return "Реальный режим: настоящие цены и аренда, " + params().terms + ". Кредит за дом или бизнес уменьшается каждый месяц, а когда он закрыт, весь доход ваш. "
                + "Раз в год зарплата растёт на " + percent(Region.current.wages) + ", цены — на " + percent(Region.current.prices) + ", аренда — на " + percent(Region.current.rents) + "; вклад от роста цен не защищён. Ставки взяты с сайтов банков и из прессы за 2026 год, перед настоящим решением уточните их в банке. "
                + "Будет долго и трудно.";
    }
}
