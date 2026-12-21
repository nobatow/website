package tm.baylyk;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.View;

/** The board: 24 cells round a 7 x 7 square, the players' chips on them, and the turn in the middle. */
final class BoardView extends View {
    static final int[] CELL_COLORS = {0xFF2E9E5B, 0xFF2F6FE4, 0xFF7A4CC2, 0xFFE0533D, 0xFFD6488F, 0xFFE09A1F, 0xFF5B6270};

    private Game game;
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG), text = new Paint(Paint.ANTI_ALIAS_FLAG), ring = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();

    BoardView(Context c) {
        super(c);
        text.setColor(0xFFFFFFFF);
        text.setTextAlign(Paint.Align.CENTER);
        text.setTypeface(Typeface.DEFAULT_BOLD);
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
        float pad = dp(8), cell = (getWidth() - 2 * pad) / 7f, gap = dp(2);
        for (int i = 0; i < Game.BOARD.length; i++) {
            int[] s = spot(i);
            int type = Game.BOARD[i];
            r.set(pad + s[0] * cell + gap, pad + s[1] * cell + gap, pad + (s[0] + 1) * cell - gap, pad + (s[1] + 1) * cell - gap);
            fill.setColor(CELL_COLORS[type]);
            canvas.drawRoundRect(r, dp(8), dp(8), fill);
            fit(Game.CELL_NAMES[type], r.width() - dp(6), dp(11));
            canvas.drawText(Game.CELL_NAMES[type], r.centerX(), r.top + dp(14), text);
        }
        if (game == null) return;

        // Chips: one place for each player in the lower half of the cell.
        int n = game.players.size();
        for (int k = 0; k < n; k++) {
            Player p = game.players.get(k);
            int[] s = spot(p.pos);
            float cx = pad + s[0] * cell + cell * (k + 1) / (n + 1f), cy = pad + s[1] * cell + cell * 0.66f, rad = cell * 0.15f;
            fill.setColor(p.color);
            canvas.drawCircle(cx, cy, rad, fill);
            ring.setStrokeWidth(dp(p == game.current() ? 3 : 1.5f));
            canvas.drawCircle(cx, cy, rad, ring);
        }

        // The middle: whose turn, the dice, the round.
        float mx = getWidth() / 2f, top = pad + cell * 1.4f;
        Paint t = new Paint(text);
        Player p = game.current();
        t.setColor(0xFF14171C);
        t.setTextSize(dp(15));
        t.setTypeface(Typeface.DEFAULT);
        canvas.drawText("Раунд " + game.round, mx, top, t);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setTextSize(dp(22));
        t.setColor(p.color);
        canvas.drawText(game.finished ? "Игра окончена" : "Ходит: " + p.name, mx, top + dp(32), t);
        if (game.lastDice > 0) {
            float d = cell * 1.3f;
            r.set(mx - d / 2, top + dp(52), mx + d / 2, top + dp(52) + d);
            fill.setColor(0xFFFFFFFF);
            canvas.drawRoundRect(r, dp(14), dp(14), fill);
            Paint edge = new Paint(ring);
            edge.setColor(0xFFC8CBD0);
            edge.setStrokeWidth(dp(2));
            canvas.drawRoundRect(r, dp(14), dp(14), edge);
            t.setColor(0xFF14171C);
            t.setTextSize(d * 0.55f);
            canvas.drawText(String.valueOf(game.lastDice), mx, r.centerY() + d * 0.2f, t);
        }
        if (p.charity > 0 && !game.finished) {
            t.setTypeface(Typeface.DEFAULT);
            t.setTextSize(dp(13));
            t.setColor(0xFFD6488F);
            canvas.drawText("Ещё " + p.charity + " хода с 2 кубиками", mx, pad + cell * 5.6f, t);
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
