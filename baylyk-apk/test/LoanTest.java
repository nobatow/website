package tm.baylyk;

/** Checks the loans and deposits of Turkmenistan against numbers worked out apart from the game. */
public class LoanTest {
    static void near(String what, double got, double want, double by) {
        if (Math.abs(got - want) > by) throw new IllegalStateException(what + ": " + got + ", expected " + want);
        System.out.println("ok " + what + ": " + got);
    }

    public static void main(String[] args) {
        Region.current = Region.ALL[2];
        Real.on = true;
        Player p = new Player("Вы", false, 0, Region.current.jobs[0]);
        Card flat = null, soft = null, biz = null;
        for (Card c : Real.small()) {
            if (c.title.equals("1-комнатная квартира")) flat = c;
            if (c.newHome) soft = c;
            if (c.title.equals("Кофейный фургон")) biz = c;
        }
        near("Rysgal, 560 000 at 6% for 15 years", Real.offers(p, flat).get(0).pay(), 4726, 2);
        near("7% for 10 years", Real.offers(p, flat).get(1).pay(), 6503, 2);
        Real.Offer one = Real.offers(p, soft).get(0);
        near("1%, 720 000, interest only", one.pay(), 600, 1);
        near("1%, after 5 years", one.payAfter(), 2714, 2);
        for (Card way : new Card[]{flat.with(Real.offers(p, flat).get(0)), soft.with(one), biz.with(Real.offers(p, biz).get(0))}) {
            Asset a = new Asset(way);
            int months = 0, steady = a.steady(), after = 0;
            while (a.mortgage > 0) {
                if (months == way.offer.grace) after = a.cf;
                a.month();
                months++;
            }
            near(way.title + ", months to pay off", months, way.offer.years * 12, 1);
            near(way.title + ", income after grace as promised", after, steady, 2);
            near(way.title + ", income once paid off", a.cf, way.cashCf, 0);
        }
        Deposit d = new Deposit(Region.current.deposits[0], 100000, 0);
        near("100 000 at 10%, a month", d.interest(), 833, 0);
        d.months = 5;
        near("taken out after 5 months, kept back", d.penalty(), 4165, 0);
        d.months = 12;
        near("taken out at the end of the term", d.penalty(), 0, 0);
        near("a teacher with no savings gets no home loan: down is own cash", Game.downNotOwn(p, flat.with(Real.offers(p, flat).get(0))) ? 1 : 0, 1, 0);
        p.cash = 300000;
        near("nor with savings, the payment is over 80% of 3000", Game.incomeCovers(p, flat.with(Real.offers(p, flat).get(0))) ? 1 : 0, 0, 0);
        near("but the 1% loan passes", Game.incomeCovers(p, soft.with(one)) ? 1 : 0, 1, 0);
        // The other countries, against numbers worked out by hand.
        Region.current = Region.ALL[1];
        p = new Player("Вы", false, 0, Region.current.jobs[0]);
        p.deposits.add(new Deposit(Region.current.deposits[0], 2000000, 0));
        near("Russia: 2 000 000 at 14.2%, a month after tax", p.interest(), 23666 - (23666 - 13333.33) * 0.13, 1);
        for (Card c : Real.small()) if (c.newHome) soft = c;
        near("Russia: no family loan without children", Real.offers(p, soft).size(), 1, 0);
        p.children = 2;
        near("Russia: two children, 5 200 000 at 8% for 30 years", Real.offers(p, soft).get(0).pay(), 38156, 2);
        near("Russia: cash loan 100 000 at 29.5% for 5 years", Player.paymentFor(100000), 3205, 6);
        Region.current = Region.ALL[0];
        p = new Player("Вы", false, 0, Region.current.jobs[0]);
        for (Card c : Real.big()) if (c.title.equals("Кафе")) biz = c;
        near("USA: SBA 360 000 at 10.25% for 10 years", Real.offers(p, biz).get(0).pay(), 4807, 3);
        near("USA: 10% down", biz.with(Real.offers(p, biz).get(0)).down, 40000, 0);
        Region.current = Region.ALL[3];
        p = new Player("Вы", false, 0, Region.current.jobs[0]);
        p.deposits.add(new Deposit(Region.current.deposits[0], 100000, 0));
        near("Germany: 100 000 at 3.9%, a month after tax", p.interest(), 325 - (325 - 83.33) * 0.26375, 1);
        for (Card c : Real.small()) {
            if (c.title.equals("1-комнатная квартира")) flat = c;
            if (c.title.equals("Кофейный фургон")) biz = c;
        }
        Card way = flat.with(Real.offers(p, flat).get(0));
        near("Germany: 20% down and 10% costs", way.down, 66000, 0);
        near("Germany: the loan is without the costs", new Asset(way).mortgage, 176000, 0);
        near("Germany: StartGeld needs no own money", biz.with(Real.offers(p, biz).get(0)).down, 0, 0);
    }
}
