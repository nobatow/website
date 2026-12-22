package tm.baylyk;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.View;

/** The board: 24 cells round a 7 x 7 square, the players' chips on them, and the turn and the dice in the middle. */
final class BoardView extends View {
    static final int[] CELL_COLORS = {0xFF17915A, 0xFF2F6FE4, 0xFF7A4CC2, 0xFFE0533D, 0xFFD6488F, 0xFFE0951A, 0xFF5B6270};
    static final String[] CELL_ICONS = {"💰", "🤝", "📈", "🧾", "❤️", "👶", "⚠️"};

    private Game game;
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG), text = new Paint(Paint.ANTI_ALIAS_FLAG), ring = new Paint(Paint.ANTI_ALIAS_FLAG), icon = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();

    BoardView(Context c) {
        super(c);
        text.setColor(0xFFFFFFFF);
        text.setTextAlign(Paint.Align.CENTER);
        text.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        icon.setTextAlign(Paint.Align.CENTER);
        ring.setStyle(Paint.Style.STROKE);
        ring.setColor(0xFFFFFFFF);
    }

    void setGame(Game g) {
        game = g;
        invalidate();
    }

    @Override
    protected void onMeasure(int w, int h) {
        int size = MeasureSpec.getSize(w);
        setMeasuredDimension(size, size);
    }

    /** Column and row of cell i, clockwise from the top left corner. */
    static int[] spot(int i) {
        if (i <= 6) return new int[]{i, 0};
        if (i <= 12) return new int[]{6, i - 6};
        if (i <= 18) return new int[]{6 - (i - 12), 6};
        return new int[]{0, 6 - (i - 18)};
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float pad = dp(4), cell = (getWidth() - 2 * pad) / 7f, gap = dp(2);
        for (int i = 0; i < Game.BOARD.length; i++) {
            int[] s = spot(i);
            int type = Game.BOARD[i];
            r.set(pad + s[0] * cell + gap, pad + s[1] * cell + gap, pad + (s[0] + 1) * cell - gap, pad + (s[1] + 1) * cell - gap);
            boolean life = Real.on && type == Game.LAYOFF; // the real mode has life events there
            fill.setColor(life ? 0xFF0E8C8C : CELL_COLORS[type]);
            canvas.drawRoundRect(r, dp(10), dp(10), fill);
            icon.setTextSize(cell * 0.30f);
            canvas.drawText(life ? "📅" : CELL_ICONS[type], r.centerX(), r.top + cell * 0.40f, icon);
            String name = L.t(life ? "Жизнь" : Game.CELL_NAMES[type]);
            fit(name, r.width() - dp(4), dp(10));
            canvas.drawText(name, r.centerX(), r.bottom - cell * 0.13f, text);
        }

        // The middle: a soft field with the round, whose turn, and the dice.
        r.set(pad + cell + gap * 3, pad + cell + gap * 3, pad + cell * 6 - gap * 3, pad + cell * 6 - gap * 3);
        fill.setColor(Ui.BG);
        canvas.drawRoundRect(r, dp(18), dp(18), fill);
        if (game == null) return;

        float mx = getWidth() / 2f, top = r.top + dp(30);
        Paint t = new Paint(text);
        Player p = game.current();
        t.setColor(Ui.MUTED);
        t.setTextSize(dp(13));
        canvas.drawText(Region.current.flag + "  " + (Real.on ? "🔥 " : "") + L.t("раунд " + game.round + " · " + Model.period(game.human() == null ? 0 : game.human().months)), mx, top, t);
        t.setColor(p.color);
        t.setTextSize(dp(19));
        t.setTypeface(Typeface.DEFAULT_BOLD);
        canvas.drawText(L.t(game.finished ? "Игра окончена" : "Ходит: " + p.name), mx, top + dp(28), t);
        if (game.lastDice > 0) drawDice(canvas, mx, top + dp(44), cell * 1.35f, game.lastDice);
        if (p.charity > 0 && !game.finished) {
            t.setTypeface(Typeface.DEFAULT);
            t.setTextSize(dp(12));
            t.setColor(0xFFD6488F);
            canvas.drawText(L.t("❤️ ещё " + p.charity + " хода с 2 кубиками"), mx, r.bottom - dp(14), t);
        }

        // Chips: one place for each player in the lower half of the cell.
        int n = game.players.size();
        for (int k = 0; k < n; k++) {
            Player o = game.players.get(k);
            int[] s = spot(o.pos);
            float cx = pad + s[0] * cell + cell * (k + 1) / (n + 1f), cy = pad + s[1] * cell + cell * 0.62f, rad = cell * 0.14f;
            fill.setColor(0x33000000);
            canvas.drawCircle(cx, cy + dp(1.5f), rad, fill);
            fill.setColor(o.color);
            canvas.drawCircle(cx, cy, rad, fill);
            ring.setStrokeWidth(dp(o == game.current() ? 3 : 1.5f));
            canvas.drawCircle(cx, cy, rad, ring);
        }
    }

    /** A white die with pips for 1 to 6, a number for more (two dice). */
    private void drawDice(Canvas canvas, float mx, float top, float d, int value) {
        RectF b = new RectF(mx - d / 2, top, mx + d / 2, top + d);
        fill.setColor(0x22000000);
        canvas.drawRoundRect(new RectF(b.left, b.top + dp(2), b.right, b.bottom + dp(2)), dp(14), dp(14), fill);
        fill.setColor(0xFFFFFFFF);
        canvas.drawRoundRect(b, dp(14), dp(14), fill);
        fill.setColor(0xFF14171C);
        if (value > 6) {
            Paint t = new Paint(text);
            t.setColor(0xFF14171C);
            t.setTypeface(Typeface.DEFAULT_BOLD);
            t.setTextSize(d * 0.5f);
            canvas.drawText(String.valueOf(value), mx, b.centerY() + d * 0.18f, t);
            return;
        }
        float q = d / 4, rad = d * 0.08f, cx = b.centerX(), cy = b.centerY();
        boolean odd = value % 2 == 1;
        if (odd) canvas.drawCircle(cx, cy, rad, fill);
        if (value >= 2) {
            canvas.drawCircle(cx - q, cy - q, rad, fill);
            canvas.drawCircle(cx + q, cy + q, rad, fill);
        }
        if (value >= 4) {
            canvas.drawCircle(cx + q, cy - q, rad, fill);
            canvas.drawCircle(cx - q, cy + q, rad, fill);
        }
        if (value == 6) {
            canvas.drawCircle(cx - q, cy, rad, fill);
            canvas.drawCircle(cx + q, cy, rad, fill);
        }
    }

    private void fit(String s, float width, float most) {
        float size = most;
        text.setTextSize(size);
        while (size > dp(7) && text.measureText(s) > width) text.setTextSize(size -= 0.5f);
    }

    private float dp(float v) {
        return v * getResources().getDisplayMetrics().density;
    }
}
