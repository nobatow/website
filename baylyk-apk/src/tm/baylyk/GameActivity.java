package tm.baylyk;

import android.app.Activity;
import android.app.Dialog;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static tm.baylyk.Model.money;
import static tm.baylyk.Model.signed;
import static tm.baylyk.Ui.*;

/** The one screen: choose a country, a job and the bots; then the board, your numbers, the bots and the events. */
public class GameActivity extends Activity implements Game.Listener {
    static final int[] COLORS = {0xFF2F6FE4, 0xFFE0533D, 0xFF17915A};
    static final String[] BOT_NAMES = {"Азат (бот)", "Майса (бот)"};

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final List<String> lines = new ArrayList<String>();
    private Ui ui;
    private Game game;
    private BoardView board;
    private TextView region, who, cash, flow, freedomText, log, debtText;
    private LinearLayout debtRow;
    private Ui.Meter freedom;
    private LinearLayout rivals;
    private Button roll;
    private ScrollView logScroll;
    private Dialog finances;
    private boolean alive = true;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        ui = new Ui(this);
        String theme = store().getString("theme", "system");
        boolean nightSystem = (getResources().getConfiguration().uiMode & android.content.res.Configuration.UI_MODE_NIGHT_MASK) == android.content.res.Configuration.UI_MODE_NIGHT_YES;
        Ui.dark(theme.equals("dark") || (theme.equals("system") && nightSystem));
        String lang = store().getString("lang", "");
        L.tk = lang.equals("tk");
        buildScreen();
        if (lang.isEmpty()) chooseLanguage();
        else offerSavedGame();
    }

    @Override
    protected void onDestroy() {
        alive = false;
        handler.removeCallbacksAndMessages(null);
        super.onDestroy();
    }

    // ---- The main screen

    /** Switches light and dark, keeps the choice, and draws the screen again with the same game. */
    private void toggleTheme() {
        Ui.dark(!Ui.isDark);
        store().edit().putString("theme", Ui.isDark ? "dark" : "light").apply();
        redraw();
    }

    /** Draws the screen again with the same game, after a change of the colors or the language. */
    private void redraw() {
        buildScreen();
        if (game != null) {
            board.setGame(game);
            for (String l : lines) log.append((log.length() > 0 ? "\n" : "") + "• " + L.t(l));
            changed();
        }
    }

    private void buildScreen() {
        getWindow().setStatusBarColor(BG);
        getWindow().setNavigationBarColor(BG);
        getWindow().getDecorView().setSystemUiVisibility(Ui.isDark ? 0 : View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR);
        LinearLayout root = ui.column();
        root.setBackgroundColor(BG);
        root.setPadding(ui.dp(12), ui.dp(8), ui.dp(12), ui.dp(12));

        LinearLayout head = ui.row();
        head.setPadding(ui.dp(4), 0, ui.dp(4), ui.dp(8));
        TextView title = ui.text("Путь к богатству", 19, INK, true);
        title.setSingleLine(true);
        title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        head.addView(title, ui.weight(1, ViewGroup.LayoutParams.WRAP_CONTENT));
        region = ui.chip("", SOFT, CARD);
        head.addView(region);
        Button lang = ui.button(L.tk ? "RU" : "TM", GHOST);
        lang.setTextSize(14);
        lang.setPadding(0, 0, 0, 0);
        lang.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                L.tk = !L.tk;
                store().edit().putString("lang", L.tk ? "tk" : "ru").apply();
                redraw();
            }
        });
        head.addView(lang, new LinearLayout.LayoutParams(ui.dp(40), ui.dp(40)));
        Button theme = ui.button(Ui.isDark ? "☀️" : "🌙", GHOST);
        theme.setTextSize(18);
        theme.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                toggleTheme();
            }
        });
        head.addView(theme, new LinearLayout.LayoutParams(ui.dp(44), ui.dp(40)));
        root.addView(head);

        LinearLayout boardCard = ui.card();
        boardCard.setPadding(ui.dp(4), ui.dp(4), ui.dp(4), ui.dp(4));
        board = new BoardView(this);
        boardCard.addView(board);
        root.addView(boardCard);

        // You: cash, the month's flow, and how far it is to freedom.
        LinearLayout me = ui.card();
        LinearLayout top = ui.row();
        top.addView(ui.dot(COLORS[0], 10));
        who = ui.text("", 14, SOFT, false);
        who.setPadding(ui.dp(8), 0, 0, 0);
        top.addView(who, ui.weight(1, ViewGroup.LayoutParams.WRAP_CONTENT));
        flow = ui.chip("", GREEN, GREEN_SOFT);
        top.addView(flow);
        me.addView(top);
        cash = ui.text("", 26, INK, true);
        me.addView(cash, ui.fill(4));
        freedom = new Ui.Meter(this);
        LinearLayout.LayoutParams mp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ui.dp(10));
        mp.topMargin = ui.dp(8);
        me.addView(freedom, mp);
        freedomText = ui.text("", 13, SOFT, false);
        me.addView(freedomText, ui.fill(6));

        // Debts in sight, with a button to pay them right here.
        debtRow = ui.row();
        debtRow.setBackground(ui.round(RED_SOFT, 14, 0));
        debtRow.setPadding(ui.dp(12), ui.dp(6), ui.dp(6), ui.dp(6));
        debtText = ui.text("", 13, INK, false);
        debtRow.addView(debtText, ui.weight(1, ViewGroup.LayoutParams.WRAP_CONTENT));
        Button pay = ui.button("Погасить", PRIMARY);
        pay.setTextSize(13);
        pay.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                showDebts();
            }
        });
        debtRow.addView(pay, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ui.dp(36)));
        me.addView(debtRow, ui.fill(10));
        root.addView(me, ui.fill(10));

        LinearLayout buttons = ui.row();
        roll = ui.button("🎲  Бросить кубик", PRIMARY);
        roll.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (game != null && game.waitingRoll) {
                    ui.enable(roll, false);
                    game.roll();
                }
            }
        });
        Button money = ui.button("📊  Финансы", SECONDARY);
        money.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                showFinances();
            }
        });
        LinearLayout.LayoutParams first = ui.weight(1.25f, ui.dp(52));
        first.setMarginEnd(ui.dp(8));
        buttons.addView(roll, first);
        buttons.addView(money, ui.weight(1, ui.dp(52)));
        root.addView(buttons, ui.fill(10));

        rivals = ui.row();
        root.addView(rivals, ui.fill(10));

        LinearLayout events = ui.card();
        events.setPadding(ui.dp(16), ui.dp(12), ui.dp(16), ui.dp(8));
        events.addView(ui.title("События"));
        logScroll = new ScrollView(this);
        log = ui.text("", 13, INK, false);
        logScroll.addView(log);
        events.addView(logScroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        View.OnClickListener all = new View.OnClickListener() {
            public void onClick(View v) {
                LinearLayout page = ui.column();
                page.setPadding(ui.dp(16), 0, ui.dp(16), ui.dp(24));
                for (int i = lines.size() - 1; i >= 0; i--) page.addView(ui.text(lines.get(i), 14, INK, false), ui.fill(10));
                ui.page("События", page).show();
            }
        };
        events.setOnClickListener(all);
        log.setOnClickListener(all);
        LinearLayout.LayoutParams ep = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1);
        ep.topMargin = ui.dp(10);
        root.addView(events, ep);

        setContentView(root);
        ui.enable(roll, false);
    }

    // ---- Saving: the game is written at the start of each turn and read when the app opens.

    private SharedPreferences store() {
        return getSharedPreferences("save", MODE_PRIVATE);
    }

    public void save() {
        if (game == null || game.finished) return;
        store().edit().putString("game", Save.write(game, Save.lastLines(lines, 60))).apply();
    }

    private void forget() {
        store().edit().remove("game").apply();
    }

    /** Asked once, on the first start; the button at the top changes it later. */
    private void chooseLanguage() {
        LinearLayout box = ui.column();
        box.addView(ui.text("Dil · Язык", 20, INK, true));
        final Dialog d = ui.sheet(box, false);
        for (final boolean turkmen : new boolean[]{true, false}) {
            option(box, turkmen ? "🇹🇲" : "🇷🇺", turkmen ? "Türkmençe" : "Русский", turkmen ? "Oýun türkmen dilinde" : "Игра на русском языке", new Runnable() {
                public void run() {
                    d.dismiss();
                    L.tk = turkmen;
                    store().edit().putString("lang", turkmen ? "tk" : "ru").apply();
                    buildScreen();
                    offerSavedGame();
                }
            });
        }
        d.show();
    }

    private void offerSavedGame() {
        final List<String> oldLog = new ArrayList<String>();
        final Game saved = Save.read(store().getString("game", null), new Random(), this, oldLog);
        if (saved == null) {
            chooseRegion();
            return;
        }
        Player me = saved.human();
        LinearLayout box = ui.column();
        box.addView(ui.text("▶️", 34, INK, false));
        box.addView(ui.text("Продолжить игру?", 20, INK, true), ui.fill(6));
        box.addView(ui.text(Region.current.flag + " " + Region.current.name + (Real.on ? " · 🔥 реальный" : "") + " · раунд " + saved.round + " · " + Model.period(me.months) + "\nВы — " + me.job.name.toLowerCase()
                + ". Наличные " + money(me.cash) + ", пассивный доход " + money(me.passive()) + " из " + money(me.expenses()) + ".", 15, SOFT, false), ui.fill(6));
        final Dialog d = ui.sheet(box, false);
        addButton(box, "Продолжить", PRIMARY, 18, new Runnable() {
            public void run() {
                d.dismiss();
                game = saved;
                board.setGame(game);
                log.setText("");
                lines.clear();
                for (String l : oldLog) log(l);
                game.resume();
            }
        });
        addButton(box, "Новая игра", SECONDARY, 8, new Runnable() {
            public void run() {
                d.dismiss();
                forget();
                chooseRegion();
            }
        });
        d.show();
    }

    // ---- Start: country, job, rivals

    private void chooseRegion() {
        LinearLayout box = ui.column();
        box.addView(ui.text("Где играем?", 20, INK, true));
        box.addView(ui.text("Зарплаты, налоги, цены и проценты — как в этой стране.", 14, SOFT, false), ui.fill(4));
        final Dialog d = ui.sheet(box, false);
        for (final Region r : Region.ALL) {
            option(box, r.flag, r.name, "Деньги: " + (r.prefix + r.suffix).trim() + " · кредит " + Math.round(r.loanRate * 100) + "% годовых", new Runnable() {
                public void run() {
                    d.dismiss();
                    Region.current = r;
                    chooseMode();
                }
            });
        }
        d.show();
    }

    private void chooseMode() {
        LinearLayout box = ui.column();
        box.addView(ui.text(Region.current.flag + " Какой режим?", 20, INK, true));
        final Dialog d = ui.sheet(box, false);
        option(box, "😊", "Обычный", "выгодные сделки ниже рынка, партия короче", new Runnable() {
            public void run() {
                d.dismiss();
                Real.on = false;
                chooseJob();
            }
        });
        option(box, "🔥", "Реальный (трудно)", "настоящие цены, банки, вклады и налоги этой страны за 2026 год. Квартира в кредит часто в убыток, партия дольше. Все ставки — в начале игры, в «Событиях»", new Runnable() {
            public void run() {
                d.dismiss();
                Real.on = true;
                chooseJob();
            }
        });
        d.show();
    }

    private void chooseJob() {
        LinearLayout box = ui.column();
        box.addView(ui.text(Region.current.flag + " Ваша профессия", 20, INK, true));
        box.addView(ui.text("Чем выше зарплата, тем выше и расходы.", 14, SOFT, false), ui.fill(4));
        final Dialog d = ui.sheet(box, false);
        final Profession[] all = Region.current.jobs;
        for (final Profession p : all) {
            Player probe = new Player("", false, 0, p);
            option(box, "👤", p.name, "зарплата " + money(p.salary) + " · расходы " + money(probe.expenses()) + " · поток " + signed(probe.cashflow()), new Runnable() {
                public void run() {
                    d.dismiss();
                    chooseBots(p);
                }
            });
        }
        option(box, "✏️", "Своя зарплата", "впишите свою профессию и зарплату", new Runnable() {
            public void run() {
                d.dismiss();
                ownJob();
            }
        });
        option(box, "🎲", "Случайная профессия", "пусть решит судьба", new Runnable() {
            public void run() {
                d.dismiss();
                chooseBots(all[new Random().nextInt(all.length)]);
            }
        });
        d.show();
    }

    /** The person types a job and a monthly salary; costs and debts follow, at the level of that salary. */
    private void ownJob() {
        LinearLayout box = ui.column();
        box.addView(ui.text(Region.current.flag + " Своя зарплата", 20, INK, true));
        box.addView(ui.text("Налоги, расходы и долги рассчитаются под вашу зарплату — как у похожей профессии в этой стране.", 14, SOFT, false), ui.fill(4));
        box.addView(ui.text("Профессия", 13, MUTED, false), ui.fill(14));
        final android.widget.EditText name = ui.number(0);
        name.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        name.setText("");
        name.setHint(L.t("например, бухгалтер"));
        name.setHintTextColor(MUTED);
        box.addView(name, ui.fill(4));
        box.addView(ui.text("Зарплата в месяц, до налогов (" + (Region.current.prefix + Region.current.suffix).trim() + ")", 13, MUTED, false), ui.fill(12));
        final android.widget.EditText salary = ui.number(Region.current.jobs[0].salary);
        box.addView(salary, ui.fill(4));
        final TextView preview = ui.text("", 14, SOFT, false);
        box.addView(preview, ui.fill(12));
        final Dialog d = ui.sheet(box, false);
        final Button go = addButton(box, "Играть", PRIMARY, 16, new Runnable() {
            public void run() {
                int pay = read(salary);
                if (pay <= 0) return;
                d.dismiss();
                chooseBots(OwnJob.make(Region.current, name.getText().toString(), pay));
            }
        });
        addButton(box, "Назад", SECONDARY, 8, new Runnable() {
            public void run() {
                d.dismiss();
                chooseJob();
            }
        });
        android.text.TextWatcher watch = new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence t, int a, int b, int c) {
            }

            public void onTextChanged(CharSequence t, int a, int b, int c) {
            }

            public void afterTextChanged(android.text.Editable e) {
                int pay = read(salary);
                ui.enable(go, pay > 0);
                if (pay <= 0) {
                    preview.setText(L.t("Впишите зарплату больше нуля."));
                    return;
                }
                Profession j = OwnJob.make(Region.current, name.getText().toString(), pay);
                Player probe = new Player("", false, 0, j);
                preview.setText(L.t("Налог " + money(j.tax) + " · расходы всего " + money(probe.expenses()) + "\nПоток " + signed(probe.cashflow()) + " в месяц · сбережения " + money(j.savings)
                        + "\nДолги: ипотека " + money(j.homeDebt) + (j.carDebt > 0 ? ", авто " + money(j.carDebt) : "") + ", " + Region.current.cardName.toLowerCase() + " " + money(j.cardDebt)));
            }
        };
        salary.addTextChangedListener(watch);
        name.addTextChangedListener(watch);
        watch.afterTextChanged(null);
        d.show();
    }

    private void chooseBots(final Profession job) {
        LinearLayout box = ui.column();
        box.addView(ui.text("Сколько соперников?", 20, INK, true));
        final Dialog d = ui.sheet(box, false);
        option(box, "🧍", "Без ботов", "играете один: за сколько лет вы станете свободны?", new Runnable() {
            public void run() {
                d.dismiss();
                start(job, 0);
            }
        });
        option(box, "🤖", "1 бот", "быстрая игра вдвоём", new Runnable() {
            public void run() {
                d.dismiss();
                start(job, 1);
            }
        });
        option(box, "🤖🤖", "2 бота", "игра втроём", new Runnable() {
            public void run() {
                d.dismiss();
                start(job, 2);
            }
        });
        d.show();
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

    /** A big tappable row in a sheet: an icon, a title and a line under it. */
    private void option(LinearLayout box, String icon, String title, String sub, final Runnable r) {
        LinearLayout row = ui.row();
        row.setBackground(ui.round(BG, 18, 0));
        row.setPadding(ui.dp(14), ui.dp(12), ui.dp(14), ui.dp(12));
        TextView i = ui.text(icon, 24, INK, false);
        i.setPadding(0, 0, ui.dp(12), 0);
        row.addView(i);
        LinearLayout t = ui.column();
        t.addView(ui.text(title, 16, INK, true));
        t.addView(ui.text(sub, 13, SOFT, false));
        row.addView(t, ui.weight(1, ViewGroup.LayoutParams.WRAP_CONTENT));
        row.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                r.run();
            }
        });
        box.addView(row, ui.fill(10));
    }

    private Button addButton(LinearLayout box, String label, int style, int top, final Runnable r) {
        Button b = ui.button(label, style);
        b.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                r.run();
            }
        });
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ui.dp(50));
        p.topMargin = ui.dp(top);
        box.addView(b, p);
        return b;
    }

    // ---- Game.Listener

    public void log(String line) {
        lines.add(line);
        if (lines.size() > 200) lines.remove(0);
        log.append((log.length() > 0 ? "\n" : "") + "• " + L.t(line));
        handler.post(new Runnable() {
            public void run() {
                logScroll.fullScroll(View.FOCUS_DOWN);
            }
        });
    }

    public void changed() {
        board.invalidate();
        region.setText(L.t(Region.current.flag + " " + Region.current.name + (Real.on ? " · 🔥" : "")));
        Player p = game.human();
        int expenses = p.expenses(), cf = p.cashflow();
        who.setText(L.t("Вы · " + p.job.name));
        cash.setText(money(p.cash));
        flow.setText(L.t(signed(cf) + " / мес"));
        flow.setTextColor(cf >= 0 ? GREEN : RED);
        flow.setBackground(ui.round(cf >= 0 ? GREEN_SOFT : RED_SOFT, 14, 0));
        int target = game.goal > 1 ? p.target : expenses;
        int steady = p.steady(); // what stays when interest-only times are over: freedom is counted from it
        float share = target == 0 ? 1 : steady / (float) target;
        freedom.set(share, share >= 1 ? GREEN : ACCENT);
        if (game.endMonth > 0) {
            int leftMonths = Math.max(0, game.endMonth - p.months);
            freedomText.setText(L.t("⏳ До конца игры: " + Model.period(leftMonths) + " · состояние " + money(p.worth())));
            freedom.set(1 - leftMonths / 120f, ACCENT);
        } else if (game.goal > 1) {
            freedomText.setText(L.t("🎯 Цель ×" + game.goal + ": пассивный " + money(steady) + " из " + money(target) + " (" + Math.min(99, Math.round(share * 100)) + "%)"));
        } else {
            freedomText.setText(L.t(p.free() ? "🎉 Свобода: пассивный доход покрывает все расходы!"
                    : "До свободы: пассивный " + money(steady) + " из " + money(expenses) + " (" + Math.min(99, Math.round(share * 100)) + "%)"
                    + (steady != p.passive() ? ". Сейчас " + money(p.passive()) + ", но льготный срок по кредиту кончится" : "")));
        }

        // One short line: each debt has its own place in the sheet behind the button, so the events keep their room.
        long owed = p.loan + (long) p.left[0] + p.left[1] + p.left[2];
        for (Asset a : p.assets) if (a.rate > 0) owed += a.mortgage;
        debtRow.setVisibility(owed > 0 ? View.VISIBLE : View.GONE);
        debtText.setText(L.t("Долги: " + money(owed) + "\nплатежи " + money(p.loanPayments()) + " в месяц" + (p.loan > 0 ? ", из них банку " + money(p.loanPayment()) : "")));

        rivals.removeAllViews();
        for (Player o : game.players) {
            if (!o.bot) continue;
            LinearLayout c = ui.row();
            c.setBackground(ui.round(CARD, 16, 0));
            c.setPadding(ui.dp(12), ui.dp(8), ui.dp(12), ui.dp(8));
            c.addView(ui.dot(o.color, 10));
            int pct = o.expenses() == 0 ? 100 : (int) Math.max(0, Math.min(100, o.steady() * 100L / o.expenses()));
            TextView t = ui.text(o.name.replace(" (бот)", "") + " · " + o.job.name.toLowerCase() + "\n" + money(o.cash) + " · свобода " + pct + "%", 12, SOFT, false);
            t.setPadding(ui.dp(8), 0, 0, 0);
            c.addView(t);
            LinearLayout.LayoutParams lp = ui.weight(1, ViewGroup.LayoutParams.WRAP_CONTENT);
            if (rivals.getChildCount() > 0) lp.setMarginStart(ui.dp(8));
            rivals.addView(c, lp);
        }
        ui.enable(roll, game.waitingRoll && !game.finished);
    }

    public void later(Runnable r, long ms) {
        if (alive) handler.postDelayed(r, ms);
    }

    public void waitForRoll() {
        ui.enable(roll, true);
    }

    public void ask(final Game.Ask a) {
        LinearLayout box = ui.column();
        box.addView(ui.text(a.title, 20, INK, true));
        box.addView(ui.text(a.message, 15, SOFT, false), ui.fill(8));
        for (String[] r : a.rows) {
            String k = r[0];
            if (k.equals("h")) {
                TextView h = ui.text(r[1], 16, INK, true);
                box.addView(h, ui.fill(14));
            } else if (k.equals("t")) {
                box.addView(ui.text(r[1], 13, MUTED, false), ui.fill(2));
            } else if (k.equals("=")) {
                box.addView(ui.divider());
                boolean minus = r[2].startsWith("−");
                box.addView(ui.line(r[1], r[2], minus ? RED : GREEN, true));
            } else {
                box.addView(ui.line(r[1], r[2], k.equals("+") ? GREEN : k.equals("-") ? RED : INK, false));
            }
        }
        final EditText number = ui.number(a.value);
        if (a.number) box.addView(number, ui.fill(12));
        if (a.say != null) {
            final TextView say = ui.text("", 14, SOFT, false);
            box.addView(say, ui.fill(6));
            android.text.TextWatcher w = new android.text.TextWatcher() {
                public void beforeTextChanged(CharSequence s, int a, int b, int c) {
                }

                public void onTextChanged(CharSequence s, int a, int b, int c) {
                }

                public void afterTextChanged(android.text.Editable e) {
                    int n;
                    try {
                        n = Integer.parseInt(number.getText().toString().trim());
                    } catch (NumberFormatException x) {
                        n = 0;
                    }
                    say.setText(L.t(a.say.say(n)));
                }
            };
            number.addTextChangedListener(w);
            w.afterTextChanged(null);
        }
        final Dialog d = ui.sheet(box, false);
        for (int i = 0; i < a.options.length; i++) {
            final int option = i;
            addButton(box, a.options[i], i == 0 ? PRIMARY : SECONDARY, i == 0 ? 18 : 8, new Runnable() {
                public void run() {
                    int n;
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
        }
        d.show();
    }

    public void over(final Player winner) {
        ui.enable(roll, false);
        LinearLayout box = ui.column();
        final Dialog d = ui.sheet(box, false);
        Player me = game.human();
        if (winner == null) {
            // The years ran out: who has the most.
            forget();
            box.addView(ui.text("⏳", 40, INK, false));
            box.addView(ui.text("Время вышло", 22, INK, true), ui.fill(6));
            box.addView(ui.text("Прошло " + Model.period(me.months) + ". Итог — чистое состояние: всё, что у вас есть, минус долги.", 15, SOFT, false), ui.fill(6));
            List<Player> order = new ArrayList<Player>(game.players);
            java.util.Collections.sort(order, new java.util.Comparator<Player>() {
                public int compare(Player x, Player y) {
                    return Long.compare(y.worth(), x.worth());
                }
            });
            for (int i = 0; i < order.size(); i++) {
                Player o = order.get(i);
                box.addView(ui.line((i == 0 ? "🥇 " : i == 1 ? "🥈 " : "🥉 ") + o.name, money(o.worth()) + " · пассивный " + money(o.passive()), o.worth() >= 0 ? GREEN : RED, i == 0), ui.fill(4));
            }
        } else {
            box.addView(ui.text(winner.bot ? "🏁" : "🏆", 40, INK, false));
            String goalText = game.goal > 1 ? "цели ×" + game.goal : "финансовой свободы";
            box.addView(ui.text(winner.bot ? "Победил соперник" : "Победа!", 22, INK, true), ui.fill(6));
            box.addView(ui.text(winner.bot
                    ? winner.name + " первым достиг " + goalText + " за " + game.round + " раундов (" + Model.period(winner.months) + " жизни).\nВаш пассивный доход: " + money(me.passive()) + " из " + money(me.expenses()) + "."
                    : "Вы достигли " + goalText + "! Пассивный доход " + money(winner.passive()) + ", расходы " + money(winner.expenses()) + ".\nРаундов: " + game.round + ", это " + Model.period(winner.months) + " жизни.", 15, SOFT, false), ui.fill(6));
            if (Real.on && !game.extended) {
                // The hard mode may go on: a goal five times as big, or ten more years.
                box.addView(ui.text("Продолжить?", 17, INK, true), ui.fill(16));
                box.addView(ui.text("Ваша цель во втором этапе: " + money(5 * me.income()) + " пассивного дохода в месяц (5 × ваш доход сейчас: зарплата " + money(me.salary()) + " + пассивный " + money(me.passive()) + ").", 13, MUTED, false), ui.fill(2));
                addButton(box, "🎯 Цель ×5: пассивный доход в 5 раз больше всего дохода сейчас", PRIMARY, 8, new Runnable() {
                    public void run() {
                        d.dismiss();
                        game.extend(5, 0);
                    }
                });
                addButton(box, "⏳ Ещё 10 лет, потом сравним состояние", SECONDARY, 8, new Runnable() {
                    public void run() {
                        d.dismiss();
                        game.extend(0, 10);
                    }
                });
            } else {
                forget();
            }
        }
        addButton(box, "Новая игра", winner == null || !Real.on || game.extended ? PRIMARY : SECONDARY, 16, new Runnable() {
            public void run() {
                d.dismiss();
                forget();
                handler.removeCallbacksAndMessages(null);
                chooseRegion();
            }
        });
        addButton(box, "Посмотреть поле", SECONDARY, 8, new Runnable() {
            public void run() {
                d.dismiss();
            }
        });
        d.show();
    }

    // ---- My finances: what comes in, what goes out, what you own and owe, and the bank.

    private void showFinances() {
        if (game == null) return;
        LinearLayout content = ui.column();
        content.setPadding(ui.dp(12), 0, ui.dp(12), ui.dp(24));
        finances = ui.page("Мои финансы", content);
        fillFinances(content);
        finances.show();
    }

    private void fillFinances(final LinearLayout content) {
        content.removeAllViews();
        final Player p = game.human();
        final boolean myTurn = !game.finished; // debts and the bank work at any moment of the game
        int cf = p.cashflow(), expenses = p.expenses();

        // Summary
        LinearLayout sum = ui.card();
        sum.addView(ui.text("Денежный поток в месяц", 14, SOFT, false));
        sum.addView(ui.text(signed(cf), 30, cf >= 0 ? GREEN : RED, true));
        sum.addView(ui.text("= доходы " + money(p.income()) + " − расходы " + money(expenses), 13, MUTED, false));
        LinearLayout stats = ui.row();
        stats.addView(stat("Наличные", money(p.cash)), ui.weight(1, ViewGroup.LayoutParams.WRAP_CONTENT));
        stats.addView(stat("Пассивный доход", money(p.passive())), ui.weight(1, ViewGroup.LayoutParams.WRAP_CONTENT));
        sum.addView(stats, ui.fill(12));
        Ui.Meter m = new Ui.Meter(this);
        float share = expenses == 0 ? 1 : p.steady() / (float) expenses;
        m.set(share, share >= 1 ? GREEN : ACCENT);
        LinearLayout.LayoutParams mp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ui.dp(10));
        mp.topMargin = ui.dp(12);
        sum.addView(m, mp);
        sum.addView(ui.text(p.free() ? "🎉 Вы свободны: пассивный доход больше расходов."
                : "До свободы не хватает " + money(expenses - p.steady()) + " постоянного пассивного дохода в месяц.", 13, SOFT, false), ui.fill(6));
        content.addView(sum, ui.fill(4));

        // Income
        LinearLayout in = section(content, "Доходы");
        in.addView(ui.line("Зарплата", money(p.salary()), INK, false));
        if (p.raise > 0) in.addView(ui.text("из них повышение +" + money(p.raise), 12, MUTED, false));
        in.addView(ui.line("Пассивный доход", money(p.passive()), GREEN, false));
        if (p.interest() > 0) in.addView(ui.text("из них проценты по вкладам " + money(p.interest()) + (p.interest() < p.interestBeforeTax() ? " после налога" : "") + (p.stop > 0 ? " (банк не платит ещё " + p.stop + " мес.)" : ""), 12, p.stop > 0 ? RED : MUTED, false));
        if (p.dividends() > 0) in.addView(ui.text("из них дивиденды " + money(p.dividends()), 12, MUTED, false));
        in.addView(ui.divider());
        in.addView(ui.line("Всего", money(p.income()), INK, true));

        // Costs
        LinearLayout out = section(content, "Расходы");
        out.addView(ui.line("Налоги", money(p.taxes()), INK, false));
        if (p.payment(0) > 0) out.addView(ui.line("Ипотека за жильё", money(p.payment(0)), INK, false));
        if (p.payment(1) > 0) out.addView(ui.line("Автокредит", money(p.payment(1)), INK, false));
        if (p.payment(2) > 0) out.addView(ui.line(Region.current.cardName, money(p.payment(2)), INK, false));
        out.addView(ui.line("Еда, связь, транспорт", money(p.living()), INK, false));
        if (p.extra > 0) out.addView(ui.text("из них инфляция +" + money(p.extra), 12, MUTED, false));
        if (p.children > 0) out.addView(ui.line("Дети (" + p.children + ")", money(p.children * p.job.child), INK, false));
        if (p.loan > 0) out.addView(ui.line("Кредит банка", money(p.loanPayment()), RED, false));
        out.addView(ui.divider());
        out.addView(ui.line("Всего", money(expenses), INK, true));

        // What you own
        LinearLayout own = section(content, "Активы");
        if (p.assets.isEmpty() && p.stocks.isEmpty()) own.addView(ui.text("Пока ничего. Ищите выгодные сделки на клетках 🤝 «Сделка».", 14, SOFT, false));
        for (Asset a : p.assets) {
            LinearLayout r = ui.line(a.name, signed(a.cf) + " / мес", a.cf >= 0 ? GREEN : RED, false);
            own.addView(r);
            own.addView(ui.text("Куплено за " + money(a.cost) + (a.mortgage <= 0 ? "" : a.rate > 0 ? " · кредит " + money(a.mortgage) + ", " + percent(a.rate) + ", ещё " + Model.period(a.monthsLeft) + " · платёж " + money(a.pay()) : " · ипотека " + money(a.mortgage)), 12, MUTED, false));
            if (a.mortgage > 0 && a.grace > 0) own.addView(ui.text("Только проценты ещё " + Model.period(a.grace) + ", потом доход " + signed(a.steady()) + " / мес", 12, MUTED, false));
        }
        for (String t : p.stocks.keySet()) {
            if (p.shares(t) == 0) continue;
            own.addView(ui.line("Акции «" + t + "»", p.shares(t) + " шт.", INK, false));
            own.addView(ui.text("Куплены за " + money(p.stocks.get(t)[1]) + " (" + Model.price((double) p.stocks.get(t)[1] / p.shares(t)) + " за акцию)" + (Real.dividend(t, p.shares(t)) > 0 && Real.on ? " · дивиденды " + money(Real.dividend(t, p.shares(t))) + "/мес" : " · дохода не дают, зарабатывают при продаже"), 12, MUTED, false));
        }

        // Savings in the bank
        if (Region.current.deposits.length > 0) {
            LinearLayout save = section(content, "Вклады");
            if (p.deposits.isEmpty()) save.addView(ui.text("Вклад приносит проценты каждый месяц, без риска арендаторов. Но цены растут, а сумма вклада нет.", 14, SOFT, false));
            for (final Deposit dep : p.deposits) {
                LinearLayout r = ui.row();
                r.setPadding(0, ui.dp(8), 0, ui.dp(8));
                LinearLayout t = ui.column();
                t.addView(ui.text(money(dep.amount) + " · +" + money(dep.interest()) + " / мес", 15, INK, true));
                t.addView(ui.text(dep.kind.name + ", " + percent(dep.kind.rate) + (dep.kind.term == 1 ? " · можно забрать в любой день" : dep.monthsToFree() == 0 ? " · сейчас без потерь" : " · до срока " + Model.period(dep.monthsToFree()) + ", раньше удержат " + money(dep.penalty())), 12, MUTED, false));
                r.addView(t, ui.weight(1, ViewGroup.LayoutParams.WRAP_CONTENT));
                Button out2 = ui.button("Забрать", SECONDARY);
                out2.setTextSize(14);
                ui.enable(out2, myTurn);
                out2.setOnClickListener(new View.OnClickListener() {
                    public void onClick(View v) {
                        game.closeDeposit(p, dep);
                        save();
                        fillFinances(content);
                    }
                });
                r.addView(out2, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ui.dp(40)));
                save.addView(r);
            }
            Button open = addButton(save, "Открыть вклад", PRIMARY, 10, new Runnable() {
                public void run() {
                    showDeposit(content);
                }
            });
            ui.enable(open, myTurn && p.cash >= Region.current.deposits[Region.current.deposits.length - 1].min);
        }

        // Where the money went: the last costs that came by surprise
        LinearLayout gone = section(content, "Куда ушли деньги");
        if (p.spent.isEmpty()) gone.addView(ui.text("Неожиданных трат пока не было.", 14, SOFT, false));
        for (int i = p.spent.size() - 1; i >= 0; i--) {
            String sp = p.spent.get(i);
            int cut = sp.lastIndexOf(": −");
            gone.addView(cut > 0 ? ui.line(sp.substring(0, cut), sp.substring(cut + 2), RED, false) : ui.text(sp, 14, INK, false));
        }

        // What you owe
        LinearLayout debts = section(content, "Долги");
        String[] names = {"Ипотека за жильё", "Автокредит", Region.current.cardName};
        int[] monthly = {p.payment(0), p.payment(1), p.payment(2)};
        boolean any = false;
        for (int i = 0; i < 3; i++) {
            final int which = i;
            int debt = game.debt(p, i);
            if (debt == 0) continue;
            any = true;
            LinearLayout r = ui.row();
            r.setPadding(0, ui.dp(8), 0, ui.dp(8));
            LinearLayout t = ui.column();
            t.addView(ui.text(names[i], 15, INK, true));
            t.addView(ui.text(money(debt) + " · платёж " + money(monthly[i]) + "/мес · ещё " + Model.period(p.term[i]), 13, SOFT, false));
            r.addView(t, ui.weight(1, ViewGroup.LayoutParams.WRAP_CONTENT));
            boolean can = myTurn && p.cash >= debt;
            Button b = ui.button(p.cash >= debt ? "Погасить" : "Мало денег", can ? PRIMARY : SECONDARY);
            b.setTextSize(14);
            ui.enable(b, can);
            b.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    game.payOff(p, which);
                    save();
                    fillFinances(content);
                }
            });
            r.addView(b, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ui.dp(40)));
            debts.addView(r);
        }
        if (!any) debts.addView(ui.text("Долгов нет 👍", 14, GREEN, true));

        // The bank
        LinearLayout bank = section(content, "Кредит банка");
        bank.addView(ui.line("Ставка", Real.percent(Region.current.rate()) + " годовых", INK, false));
        bank.addView(ui.line("Ваш долг", money(p.loan), p.loan > 0 ? RED : INK, false));
        bank.addView(ui.line("Платёж в месяц", money(p.loanPayment()), INK, false));
        if (p.loan > 0) bank.addView(ui.line("Будет выплачен через", Model.period(p.loanLeft), INK, false));
        if (Region.current.max() > 0) bank.addView(ui.line("Лимит банка", money(Region.current.max()) + " (можно ещё " + money(Game.canLend(p)) + ")", INK, false));
        bank.addView(ui.text("Сумма (кратно " + money(Game.loanStep()) + "):", 13, SOFT, false), ui.fill(8));
        final EditText amount = ui.number(Game.loanStep());
        bank.addView(amount, ui.fill(6));
        LinearLayout quick = ui.row();
        int[] steps = {1, 5, 10};
        for (final int k : steps) {
            Button q = ui.button(money(Game.loanStep() * k), SECONDARY);
            q.setTextSize(13);
            q.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    amount.setText(String.valueOf(Game.loanStep() * k));
                }
            });
            LinearLayout.LayoutParams lp = ui.weight(1, ui.dp(38));
            if (quick.getChildCount() > 0) lp.setMarginStart(ui.dp(6));
            quick.addView(q, lp);
        }
        bank.addView(quick, ui.fill(8));
        LinearLayout acts = ui.row();
        Button take = ui.button("Взять", PRIMARY);
        Button give = ui.button("Погасить", SECONDARY);
        ui.enable(take, myTurn);
        ui.enable(give, myTurn && p.loan > 0 && p.cash > 0);
        take.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                game.takeLoan(p, read(amount));
                save();
                fillFinances(content);
            }
        });
        give.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                game.repayLoan(p, read(amount));
                save();
                fillFinances(content);
            }
        });
        LinearLayout.LayoutParams tp = ui.weight(1, ui.dp(48));
        tp.setMarginEnd(ui.dp(8));
        acts.addView(take, tp);
        acts.addView(give, ui.weight(1, ui.dp(48)));
        bank.addView(acts, ui.fill(10));
        if (p.loan > 0) {
            Button all = ui.button("Погасить весь кредит (" + money(p.loan) + ")", GHOST);
            ui.enable(all, myTurn && p.cash >= p.loan);
            all.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    game.repayLoan(p, p.loan);
                    save();
                    fillFinances(content);
                }
            });
            bank.addView(all, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ui.dp(44)));
        }

        // A new game
        Button restart = ui.button("Начать новую игру", DANGER);
        restart.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                confirmRestart();
            }
        });
        LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ui.dp(48));
        rp.topMargin = ui.dp(20);
        content.addView(restart, rp);
    }

    private static String percent(double rate) {
        return Real.percent(rate);
    }

    /** A new deposit: type the sum, then choose the bank and the term. */
    private void showDeposit(final LinearLayout content) {
        final Player p = game.human();
        LinearLayout box = ui.column();
        box.addView(ui.text("Новый вклад", 20, INK, true));
        box.addView(ui.text("У вас " + money(p.cash) + ". Проценты приходят каждый месяц" + (Region.current.taxOnInterest == 0 ? "" : Region.current.taxFree > 0 ? ", сверх " + money(Region.current.taxFree) + " в год с них берут налог" : ", с них берут налог") + ". Если забрать раньше срока, проценты за этот срок удержат.", 14, SOFT, false), ui.fill(4));
        box.addView(ui.text("Сумма", 13, MUTED, false), ui.fill(14));
        final EditText sum = ui.number(p.cash / 2 / 100 * 100);
        box.addView(sum, ui.fill(4));
        final Dialog d = ui.sheet(box, true);
        final Button[] rows = new Button[Region.current.deposits.length];
        for (int i = 0; i < rows.length; i++) {
            final DepositKind k = Region.current.deposits[i];
            rows[i] = addButton(box, "", i == 0 ? PRIMARY : SECONDARY, i == 0 ? 14 : 8, new Runnable() {
                public void run() {
                    if (!game.openDeposit(p, k, read(sum))) return;
                    save();
                    d.dismiss();
                    fillFinances(content);
                }
            });
            rows[i].setTextSize(13);
        }
        android.text.TextWatcher w = new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence t, int a, int b, int c) {
            }

            public void onTextChanged(CharSequence t, int a, int b, int c) {
            }

            public void afterTextChanged(android.text.Editable e) {
                int put = read(sum);
                for (int i = 0; i < rows.length; i++) {
                    DepositKind k = Region.current.deposits[i];
                    boolean ok = put >= k.min && put <= p.cash;
                    rows[i].setText(L.t(k.name + ", " + percent(k.rate) + (put < k.min ? ": от " + money(k.min) : ": +" + money(new Deposit(k, put, 0).interest()) + " / мес")));
                    ui.enable(rows[i], ok);
                }
            }
        };
        sum.addTextChangedListener(w);
        w.afterTextChanged(null);
        addButton(box, "Закрыть", GHOST, 8, new Runnable() {
            public void run() {
                d.dismiss();
            }
        });
        d.show();
    }

    /** What the monthly payment would be with this much still owed. */
    private interface PayFor {
        int pay(int owed);
    }

    private interface Paid {
        void paid(int put);
    }

    /** Part of a debt: a field for the sum, a button, and a line that says what the payment becomes. */
    private void partPay(LinearLayout box, final Player p, final int debt, final PayFor calc, final Paid act) {
        LinearLayout partRow = ui.row();
        final EditText sum = ui.number(Math.max(0, Math.min(p.cash, Math.min(debt, Game.loanStep() * 10))));
        partRow.addView(sum, ui.weight(1, ViewGroup.LayoutParams.WRAP_CONTENT));
        final Button part = ui.button("Внести", PRIMARY);
        part.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                act.paid(read(sum));
            }
        });
        LinearLayout.LayoutParams pp = new LinearLayout.LayoutParams(ui.dp(110), ui.dp(48));
        pp.setMarginStart(ui.dp(8));
        partRow.addView(part, pp);
        box.addView(partRow, ui.fill(8));
        final TextView after = ui.text("", 13, SOFT, false);
        box.addView(after, ui.fill(4));
        android.text.TextWatcher w = new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence t, int a, int b, int c) {
            }

            public void onTextChanged(CharSequence t, int a, int b, int c) {
            }

            public void afterTextChanged(android.text.Editable e) {
                int put = Math.min(read(sum), Math.min(debt, p.cash)), now = calc.pay(debt), then = calc.pay(debt - put);
                ui.enable(part, put > 0);
                after.setText(L.t(put <= 0 ? "Впишите сумму (у вас " + money(p.cash) + ")."
                        : "Внесёте " + money(put) + ": долг " + money(debt - put) + ", платёж " + money(now) + " → " + money(then) + " в месяц (поток +" + money(now - then) + ")."));
            }
        };
        sum.addTextChangedListener(w);
        w.afterTextChanged(null);
    }

    /** All debts in one sheet, each with its own button; the bank loan can be paid in full or in part. */
    private void showDebts() {
        if (game == null) return;
        final Player p = game.human();
        LinearLayout box = ui.column();
        box.addView(ui.text("Погасить долги", 20, INK, true));
        box.addView(ui.text("Наличные: " + money(p.cash) + ". Погашенный долг больше не стоит денег каждый месяц.", 14, SOFT, false), ui.fill(4));
        final Dialog d = ui.sheet(box, true);
        final Runnable again = new Runnable() {
            public void run() {
                save();
                changed();
                d.dismiss();
                showDebts();
            }
        };
        if (p.loan > 0) {
            box.addView(ui.text("🏦 Кредит банка: " + money(p.loan) + "\nплатёж " + money(p.loanPayment()) + " в месяц, " + Real.percent(Region.current.rate()) + " годовых, ещё " + Model.period(p.loanLeft), 15, INK, true), ui.fill(16));
            final int part = Math.min(p.loan, p.cash);
            if (p.cash >= p.loan) {
                addButton(box, "Погасить весь кредит", PRIMARY, 8, new Runnable() {
                    public void run() {
                        game.repayLoan(p, p.loan);
                        again.run();
                    }
                });
            } else if (part > 0) {
                addButton(box, "Погасить сколько хватит: " + money(part), PRIMARY, 8, new Runnable() {
                    public void run() {
                        game.repayLoan(p, part);
                        again.run();
                    }
                });
            } else {
                box.addView(ui.text("Нет наличных, чтобы гасить.", 13, MUTED, false), ui.fill(6));
            }
            if (part > Game.loanStep()) {
                addButton(box, "Погасить " + money(Game.loanStep()), SECONDARY, 8, new Runnable() {
                    public void run() {
                        game.repayLoan(p, Game.loanStep());
                        again.run();
                    }
                });
            }
        }
        String[] names = {"🏠 Ипотека за жильё", "🚗 Автокредит", "💳 " + Region.current.cardName};
        int[] monthly = {p.payment(0), p.payment(1), p.payment(2)};
        for (int i = 0; i < 3; i++) {
            final int which = i;
            int debt = game.debt(p, i);
            if (debt == 0) continue;
            box.addView(ui.text(names[i] + ": осталось " + money(debt) + "\n" + (Region.current.debtRates[i] > 0 ? percent(Region.current.debtRates[i]) + ", " : "") + "ещё " + Model.period(p.term[i]) + ", платёж " + money(monthly[i]) + " в месяц", 15, INK, true), ui.fill(16));
            partPay(box, p, debt, new PayFor() {
                public int pay(int owed) {
                    return p.paymentOn(which, owed);
                }
            }, new Paid() {
                public void paid(int put) {
                    game.payDebt(p, which, put);
                    again.run();
                }
            });
            Button b = addButton(box, p.cash >= debt ? "Погасить всё: " + money(debt) : "Чтобы закрыть всё, не хватает " + money(debt - p.cash), p.cash >= debt ? SECONDARY : GHOST, 6, new Runnable() {
                public void run() {
                    game.payOff(p, which);
                    again.run();
                }
            });
            ui.enable(b, p.cash >= debt);
        }
        boolean onAssets = false;
        for (final Asset a : p.assets) {
            if (a.rate <= 0 || a.mortgage <= 0) continue;
            onAssets = true;
            box.addView(ui.text("🏘 " + a.name + ": осталось " + money(a.mortgage) + "\n" + percent(a.rate) + ", ещё " + Model.period(a.monthsLeft) + ", платёж " + money(a.pay()) + " в месяц", 15, INK, true), ui.fill(16));
            partPay(box, p, a.mortgage, new PayFor() {
                public int pay(int owed) {
                    return a.payAt(owed);
                }
            }, new Paid() {
                public void paid(int put) {
                    game.payAsset(p, a, put);
                    again.run();
                }
            });
        }
        if (!onAssets && p.loan == 0 && game.debt(p, 0) + game.debt(p, 1) + game.debt(p, 2) == 0) box.addView(ui.text("Долгов нет 👍", 15, GREEN, true), ui.fill(16));
        addButton(box, "Закрыть", SECONDARY, 20, new Runnable() {
            public void run() {
                d.dismiss();
            }
        });
        d.show();
    }

    private LinearLayout section(LinearLayout content, String title) {
        LinearLayout c = ui.card();
        c.addView(ui.title(title));
        content.addView(c, ui.fill(12));
        return c;
    }

    private LinearLayout stat(String label, String value) {
        LinearLayout s = ui.column();
        s.addView(ui.text(label, 12, MUTED, false));
        s.addView(ui.text(value, 17, INK, true));
        return s;
    }

    private int read(EditText e) {
        try {
            return Math.max(0, Integer.parseInt(e.getText().toString().trim()));
        } catch (NumberFormatException x) {
            return 0;
        }
    }

    private void confirmRestart() {
        LinearLayout box = ui.column();
        box.addView(ui.text("Начать новую игру?", 20, INK, true));
        box.addView(ui.text("Текущая игра будет потеряна.", 15, SOFT, false), ui.fill(6));
        final Dialog d = ui.sheet(box, true);
        addButton(box, "Начать заново", DANGER, 18, new Runnable() {
            public void run() {
                d.dismiss();
                if (finances != null) finances.dismiss();
                handler.removeCallbacksAndMessages(null);
                game.finished = true;
                forget();
                chooseRegion();
            }
        });
        addButton(box, "Отмена", SECONDARY, 8, new Runnable() {
            public void run() {
                d.dismiss();
            }
        });
        d.show();
    }
}
