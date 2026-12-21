package tm.baylyk;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static tm.baylyk.Model.money;
import static tm.baylyk.Model.signed;

/** The one screen: choose a job and the bots, then the board, your numbers, the bots and the log. */
public class GameActivity extends Activity implements Game.Listener {
    static final int INK = 0xFF14171C, SOFT = 0xFF55585D, GROUND = 0xFFF1F3F7, ACCENT = 0xFF2F6FE4;
    static final int[] COLORS = {0xFF2F6FE4, 0xFFE0533D, 0xFF2E9E5B};
    static final String[] BOT_NAMES = {"Азат (бот)", "Майса (бот)"};

    private final Handler handler = new Handler(Looper.getMainLooper());
    private Game game;
    private BoardView board;
    private TextView me, bots, log;
    private ProgressBar freedom;
    private Button roll, money;
    private ScrollView logScroll;
    private boolean alive = true;
    private final List<String> lines = new ArrayList<String>();

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        buildScreen();
        offerSavedGame();
    }

    @Override
    protected void onDestroy() {
        alive = false;
        handler.removeCallbacksAndMessages(null);
        super.onDestroy();
    }

    private void buildScreen() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(GROUND);

        board = new BoardView(this);
        root.addView(board, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(16), dp(4), dp(16), dp(8));

        me = text(15, INK, false);
        body.addView(me);
        freedom = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        freedom.setMax(100);
        body.addView(freedom, params(dp(6), dp(10)));
        TextView goal = text(12, SOFT, false);
        goal.setText("Полоса: пассивный доход / расходы. Заполните её — и вы свободны.");
        body.addView(goal);

        LinearLayout buttons = new LinearLayout(this);
        buttons.setOrientation(LinearLayout.HORIZONTAL);
        roll = button("Бросить кубик", true);
        roll.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (game != null && game.waitingRoll) {
                    roll.setEnabled(false);
                    game.roll();
                }
            }
        });
        money = button("Мои финансы", false);
        money.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                showFinances();
            }
        });
        LinearLayout.LayoutParams half = new LinearLayout.LayoutParams(0, dp(52), 1);
        half.setMarginEnd(dp(8));
        buttons.addView(roll, half);
        buttons.addView(money, new LinearLayout.LayoutParams(0, dp(52), 1));
        body.addView(buttons, params(dp(10), dp(52)));

        bots = text(13, SOFT, false);
        body.addView(bots, params(dp(8), ViewGroup.LayoutParams.WRAP_CONTENT));

        logScroll = new ScrollView(this);
        log = text(13, INK, false);
        log.setLineSpacing(dp(2), 1f);
        logScroll.addView(log);
        GradientDrawable box = new GradientDrawable();
        box.setColor(0xFFFFFFFF);
        box.setCornerRadius(dp(12));
        logScroll.setBackground(box);
        logScroll.setPadding(dp(12), dp(8), dp(12), dp(8));
        body.addView(logScroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        ((LinearLayout.LayoutParams) logScroll.getLayoutParams()).topMargin = dp(8);

        root.addView(body, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        setContentView(root);
        roll.setEnabled(false);
    }

    // ---- Start

    // ---- Saving: the game is written at the start of each turn and read when the app opens.

    private android.content.SharedPreferences store() {
        return getSharedPreferences("save", MODE_PRIVATE);
    }

    public void save() {
        if (game == null || game.finished) return;
        store().edit().putString("game", Save.write(game, Save.lastLines(lines, 60))).apply();
    }

    private void forget() {
        store().edit().remove("game").apply();
    }

    private void offerSavedGame() {
        final List<String> oldLog = new ArrayList<String>();
        final Game saved = Save.read(store().getString("game", null), new Random(), this, oldLog);
        if (saved == null) {
            chooseRegion();
            return;
        }
        Player me = saved.human();
        new AlertDialog.Builder(this).setTitle("Продолжить игру?").setCancelable(false)
                .setMessage(Region.current.name + ", раунд " + saved.round + ".\nВы — " + me.job.name.toLowerCase() + ", наличные " + money(me.cash) + ", пассивный доход " + money(me.passive()) + " из " + money(me.expenses()) + ".")
                .setPositiveButton("Продолжить", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int which) {
                        game = saved;
                        board.setGame(game);
                        log.setText("");
                        lines.clear();
                        for (String l : oldLog) log(l);
                        game.resume();
                    }
                })
                .setNegativeButton("Новая игра", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int which) {
                        forget();
                        chooseRegion();
                    }
                }).show();
    }

    private void chooseRegion() {
        final String[] names = new String[Region.ALL.length];
        for (int i = 0; i < names.length; i++) names[i] = Region.ALL[i].name;
        new AlertDialog.Builder(this).setTitle("Путь к богатству: где играем?").setCancelable(false)
                .setItems(names, new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int which) {
                        Region.current = Region.ALL[which];
                        chooseJob();
                    }
                }).show();
    }

    private void chooseJob() {
        final Profession[] all = Region.current.jobs;
        final String[] jobs = new String[all.length + 1];
        for (int i = 0; i < all.length; i++) {
            Profession p = all[i];
            jobs[i] = p.name + " — зарплата " + money(p.salary);
        }
        jobs[jobs.length - 1] = "Случайная профессия";
        new AlertDialog.Builder(this).setTitle(Region.current.name + ": ваша профессия").setCancelable(false)
                .setItems(jobs, new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int which) {
                        chooseBots(which < all.length ? all[which] : all[new Random().nextInt(all.length)]);
                    }
                }).show();
    }

    private void chooseBots(final Profession job) {
        new AlertDialog.Builder(this).setTitle("Сколько соперников?").setCancelable(false)
                .setItems(new String[]{"1 бот", "2 бота"}, new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int which) {
                        start(job, which + 1);
                    }
                }).show();
    }

    private void start(Profession job, int botCount) {
        Random rnd = new Random();
        game = new Game(rnd, this);
        game.players.add(new Player("Вы", false, COLORS[0], job));
        for (int i = 0; i < botCount; i++) game.players.add(new Player(BOT_NAMES[i], true, COLORS[i + 1], Region.current.jobs[rnd.nextInt(Region.current.jobs.length)]));
        board.setGame(game);
        log.setText("");
        lines.clear();
        game.start();
    }

    // ---- Game.Listener

    public void log(String line) {
        lines.add(line);
        if (lines.size() > 200) lines.remove(0);
        log.append((log.length() > 0 ? "\n" : "") + "• " + line);
        handler.post(new Runnable() {
            public void run() {
                logScroll.fullScroll(View.FOCUS_DOWN);
            }
        });
    }

    public void changed() {
        board.invalidate();
        Player p = game.human();
        int expenses = p.expenses();
        me.setText("Вы — " + p.job.name + "\nНаличные: " + money(p.cash) + "   Поток: " + signed(p.cashflow()) + "/мес"
                + "\nПассивный доход: " + money(p.passive()) + " из " + money(expenses) + " расходов");
        freedom.setProgress(expenses == 0 ? 100 : Math.min(100, p.passive() * 100 / expenses));
        StringBuilder b = new StringBuilder();
        for (Player o : game.players) {
            if (!o.bot) continue;
            if (b.length() > 0) b.append('\n');
            b.append(o.name).append(", ").append(o.job.name.toLowerCase()).append(": наличные ").append(money(o.cash))
                    .append(", пассивный ").append(money(o.passive())).append(" из ").append(money(o.expenses()));
        }
        bots.setText(b);
        roll.setEnabled(game.waitingRoll && !game.finished);
    }

    public void later(Runnable r, long ms) {
        if (alive) handler.postDelayed(r, ms);
    }

    public void waitForRoll() {
        roll.setEnabled(true);
    }

    public void ask(final Game.Ask a) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(24), dp(8), dp(24), dp(16));
        TextView msg = text(16, INK, false);
        msg.setText(a.message);
        msg.setLineSpacing(dp(2), 1f);
        box.addView(msg);
        final EditText number = new EditText(this);
        if (a.number) {
            number.setInputType(InputType.TYPE_CLASS_NUMBER);
            number.setText(String.valueOf(a.value));
            number.setSelectAllOnFocus(true);
            box.addView(number, params(dp(8), ViewGroup.LayoutParams.WRAP_CONTENT));
        }
        ScrollView scroll = new ScrollView(this);
        scroll.addView(box);
        final AlertDialog d = new AlertDialog.Builder(this).setTitle(a.title).setView(scroll).setCancelable(false).create();
        for (int i = 0; i < a.options.length; i++) {
            final int option = i;
            Button b = button(a.options[i], i == 0);
            b.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    int n = 0;
                    try {
                        n = Integer.parseInt(number.getText().toString().trim());
                    } catch (NumberFormatException e) {
                        n = 0;
                    }
                    n = Math.max(0, Math.min(n, a.max));
                    d.dismiss();
                    a.answer.done(option, n);
                }
            });
            box.addView(b, params(dp(i == 0 ? 16 : 8), dp(48)));
        }
        d.show();
    }

    public void over(Player winner) {
        roll.setEnabled(false);
        forget();
        String msg = winner.bot
                ? winner.name + " первым вышел к финансовой свободе за " + game.round + " раундов.\nВаш пассивный доход: " + money(game.human().passive()) + " из " + money(game.human().expenses()) + "."
                : "Вы финансово свободны! Пассивный доход " + money(winner.passive()) + " больше всех расходов " + money(winner.expenses()) + ".\nРаундов: " + game.round + ".";
        new AlertDialog.Builder(this).setTitle(winner.bot ? "Победил соперник" : "Победа!").setMessage(msg).setCancelable(false)
                .setPositiveButton("Новая игра", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int which) {
                        handler.removeCallbacksAndMessages(null);
                        chooseRegion();
                    }
                })
                .setNegativeButton("Посмотреть поле", null).show();
    }

    // ---- Your finances: the statement, loans and paying off debts.

    private void showFinances() {
        if (game == null) return;
        final Player p = game.human();
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(24), dp(8), dp(24), dp(16));

        StringBuilder s = new StringBuilder();
        s.append("ДОХОДЫ\nЗарплата: ").append(money(p.job.salary)).append("\nПассивный доход: ").append(money(p.passive()));
        s.append("\n\nРАСХОДЫ\nНалоги: ").append(money(p.job.tax));
        if (!p.homePaid) s.append("\nИпотека за жильё: ").append(money(p.job.home));
        if (!p.carPaid) s.append("\nАвтокредит: ").append(money(p.job.car));
        if (!p.cardPaid) s.append("\n").append(Region.current.cardName).append(": ").append(money(p.job.card));
        s.append("\nПрочие расходы: ").append(money(p.job.other));
        if (p.children > 0) s.append("\nДети (").append(p.children).append("): ").append(money(p.children * p.job.child));
        if (p.loan > 0) s.append("\nКредит банка: ").append(money(p.loanPayment()));
        s.append("\nВсего: ").append(money(p.expenses()));
        s.append("\n\nДЕНЕЖНЫЙ ПОТОК: ").append(signed(p.cashflow())).append(" в месяц\nНаличные: ").append(money(p.cash));
        s.append("\n\nАКТИВЫ");
        if (p.assets.isEmpty() && p.stocks.isEmpty()) s.append("\nПока нет. Ищите сделки!");
        for (Asset a : p.assets) s.append("\n").append(a.name).append(": ").append(signed(a.cf)).append("/мес").append(a.mortgage > 0 ? ", ипотека " + money(a.mortgage) : "");
        for (String t : p.stocks.keySet()) if (p.shares(t) > 0) s.append("\nАкции «").append(t).append("»: ").append(p.shares(t)).append(" шт., куплены за ").append(money(p.stocks.get(t)[1]));
        s.append("\n\nДОЛГИ");
        if (!p.homePaid) s.append("\nИпотека: ").append(money(p.job.homeDebt));
        if (!p.carPaid) s.append("\nАвтокредит: ").append(money(p.job.carDebt));
        if (!p.cardPaid) s.append("\n").append(Region.current.cardName).append(": ").append(money(p.job.cardDebt));
        if (p.loan > 0) s.append("\nКредит банка: ").append(money(p.loan)).append(" (").append(Math.round(Region.current.loanRate * 100)).append("% годовых, платёж ").append(money(p.loanPayment())).append("/мес)");

        TextView statement = text(15, INK, false);
        statement.setText(s);
        statement.setLineSpacing(dp(2), 1f);
        box.addView(statement);

        ScrollView scroll = new ScrollView(this);
        scroll.addView(box);
        final AlertDialog d = new AlertDialog.Builder(this).setTitle("Мои финансы").setView(scroll).setPositiveButton("Закрыть", null).create();

        boolean myTurn = game.waitingRoll && game.current() == p && !game.finished;
        if (!myTurn) {
            TextView note = text(13, SOFT, false);
            note.setText("Кредиты и погашение долгов — в свой ход, до броска кубика.");
            box.addView(note, params(dp(12), ViewGroup.LayoutParams.WRAP_CONTENT));
        } else {
            action(box, d, "Взять кредит " + money(Game.loanStep()), true, new Runnable() {
                public void run() {
                    game.takeLoan(p);
                }
            });
            action(box, d, "Погасить кредит " + money(Math.min(Game.loanStep(), p.loan)), p.loan > 0 && p.cash >= Math.min(Game.loanStep(), p.loan), new Runnable() {
                public void run() {
                    game.repayLoan(p);
                }
            });
            String[] names = {"ипотеку", "автокредит", Region.current.cardName.toLowerCase()};
            for (int i = 0; i < 3; i++) {
                final int which = i;
                int debt = game.debt(p, i);
                if (debt > 0) action(box, d, "Погасить " + names[i] + " (" + money(debt) + ")", p.cash >= debt, new Runnable() {
                    public void run() {
                        game.payOff(p, which);
                    }
                });
            }
        }
        Button restart = button("Начать новую игру", false);
        restart.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                new AlertDialog.Builder(GameActivity.this).setTitle("Начать новую игру?").setMessage("Текущая игра будет потеряна.")
                        .setPositiveButton("Начать заново", new DialogInterface.OnClickListener() {
                            public void onClick(DialogInterface x, int which) {
                                d.dismiss();
                                handler.removeCallbacksAndMessages(null);
                                game.finished = true;
                                forget();
                                chooseRegion();
                            }
                        })
                        .setNegativeButton("Отмена", null).show();
            }
        });
        box.addView(restart, params(dp(20), dp(48)));
        d.show();
    }

    private void action(LinearLayout box, final AlertDialog d, String label, boolean enabled, final Runnable r) {
        Button b = button(label, false);
        b.setEnabled(enabled);
        b.setAlpha(enabled ? 1f : 0.4f);
        b.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                r.run();
                save();
                d.dismiss();
                showFinances();
            }
        });
        box.addView(b, params(dp(8), dp(48)));
    }

    // ---- Little helpers

    private TextView text(int sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setTextSize(sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    private Button button(String label, boolean main) {
        Button b = new Button(this);
        b.setText(label);
        b.setAllCaps(false);
        b.setTextSize(15);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setGravity(Gravity.CENTER);
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(24));
        if (main) {
            bg.setColor(ACCENT);
            b.setTextColor(0xFFFFFFFF);
        } else {
            bg.setColor(0xFFFFFFFF);
            bg.setStroke(dp(1), 0xFFC8CBD0);
            b.setTextColor(INK);
        }
        b.setBackground(bg);
        b.setStateListAnimator(null);
        return b;
    }

    private LinearLayout.LayoutParams params(int top, int height) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, height);
        p.topMargin = top;
        return p;
    }

    private int dp(float v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
