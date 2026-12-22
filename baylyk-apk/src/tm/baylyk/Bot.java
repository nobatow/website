package tm.baylyk;

/** How a bot plays: keep a cushion of cash, buy what pays for itself, sell when the profit is clear. */
final class Bot {
    private Bot() {
    }

    static int cushion(Player p) {
        return Math.max(Region.current.amount(1500), p.expenses());
    }

    static boolean wantsBig(Game g, Player p) {
        return p.cash >= Region.current.amount(60000);
    }

    static boolean wantsAsset(Player p, Card c) {
        if (c.cf <= 0) return p.cash - c.down > cushion(p) * 4; // land: only with spare money
        int need = c.down - (p.cash - cushion(p));
        if (need <= 0) return true;
        int loan = Game.roundUp(need);
        // A bank loan is paid off in about 2 years, the income stays: worth it if the month still ends above 0.
        return p.cashflow() + c.cf - Player.paymentFor(loan) > 0 && loan <= c.cf * 36;
    }

    /** The real mode: 1 with the best loan the bank gives (way, may be null), 2 for cash, 0 no. A loan only if it pays for itself, after its grace time too. */
    static int realChoice(Player p, Card way, Card c) {
        boolean beatsBank = Region.current.deposits.length == 0 || c.cashCf * 12.0 / c.cost > Region.current.deposits[0].rate;
        if (c.cashCf > 0 && beatsBank && p.cash - c.cost - c.fee > cushion(p)) return 2;
        if (way != null && way.cf > 0 && c.cashCf - way.offer.payAfter() > 0 && wantsAsset(p, way)) return 1;
        if (!beatsBank) return 0;
        if (c.cashCf > 0) {
            int loan = Game.roundUp(c.cost + c.fee - (p.cash - cushion(p)));
            if (p.cashflow() + c.cashCf - Player.paymentFor(loan) > 0 && loan <= c.cashCf * 36) return 2;
        }
        return 0;
    }

    /** Shares to buy (above 0), to sell (below 0), or 0. */
    static int stockMove(Player p, Card c) {
        if (sellsStock(p, c)) return -p.shares(c.ticker);
        if (c.base <= 10 && c.base > 1) {
            int budget = (int) ((p.cash - cushion(p)) * 0.4);
            int n = budget / c.price / 10 * 10;
            return Math.max(0, n);
        }
        return 0;
    }

    static boolean sellsStock(Player p, Card c) {
        int[] h = p.stocks.get(c.ticker);
        return h != null && h[0] > 0 && c.base >= 20 && (long) c.price * h[0] > h[1] * 1.3;
    }

    static boolean sellsAsset(Player p, Asset a, int price) {
        int gain = price - a.mortgage;
        return gain > 0 && gain >= a.down + a.cf * 24;
    }

    static boolean gives(Player p, int gift) {
        return p.cash - gift > cushion(p) * 2;
    }

    /** After its turn: pay back loans and the dearest debts when cash allows. */
    static void tidy(Game g, Player p) {
        while (p.loan > 0 && p.cash - Game.loanStep() > cushion(p) * 2 && g.repayLoan(p, Game.loanStep())) { }
        // Spare money goes to the best deposit; enough stays for the first payment on a small deal.
        if (Region.current.deposits.length > 0 && p.loan == 0) {
            int spare = (p.cash - cushion(p) * 3 - Region.current.amount(40000)) / Game.loanStep() * Game.loanStep();
            if (spare >= Math.max(10 * Game.loanStep(), Region.current.deposits[0].min)) g.openDeposit(p, Region.current.deposits[0], spare);
        }
        if (g.debt(p, Game.CARD) > 0 && p.cash - g.debt(p, Game.CARD) > cushion(p) * 3) g.payOff(p, Game.CARD);
        if (g.debt(p, Game.CAR) > 0 && p.cash - g.debt(p, Game.CAR) > cushion(p) * 3) g.payOff(p, Game.CAR);
    }
}
