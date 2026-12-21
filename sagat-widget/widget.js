// Sagat: the time ticking, the day on a calendar leaf, the month as a grid where there is room.
const M = Modifier, { Normal, SemiBold, Bold } = FontWeight;
const K = { ground: ColorProvider("#EDF0F5", "#22262E"), ink: ColorProvider("#14171C", "#F2F4F7"), soft: ColorProvider("#55585D", "#BABCC0"), muted: ColorProvider("#696C71", "#A1A4A9"), accent: ColorProvider("#1F4FD1", "#9DBBFF"), onAccent: ColorProvider("#EDF0F5", "#22262E"), paper: ColorProvider("#FFFFFF", "#EDEDED"), onMate: ColorProvider("#14171C", "#22262E") };

const DAYS = ["Ýekşenbe", "Duşenbe", "Sişenbe", "Çarşenbe", "Penşenbe", "Anna", "Şenbe"];   // 0 is Sunday
const HEADS = ["Du", "Si", "Ça", "Pe", "An", "Şe", "Ýe"];   // the week starts on Monday
const MONTHS = ["Ýanwar", "Fewral", "Mart", "Aprel", "Maý", "Iýun", "Iýul", "Awgust", "Sentýabr", "Oktýabr", "Noýabr", "Dekabr"];

// from start.js and parts.js, as they are
const edge = ctx => (ctx.width < 150 || ctx.height < 130 ? 16 : 20);
const say = (text, size, weight, color, m = M, more) => Text(String(text), m, { fontSize: size, fontWeight: weight, color, letterSpacing: 0, maxLines: 1, overflow: TextOverflow.Ellipsis, ...(more?.maxLines > 1 && size < 20 ? { lineHeight: size * 1.3 } : {}), ...more });
const label = (K, text, icon, m = M) => Row(m, { verticalAlignment: Alignment.CenterVertically, horizontalArrangement: Arrangement.spacedBy(6) }, icon ? Icon(icon, M.size(20), { tint: K.ink }) : null, say(text, 15, FontWeight.Normal, K.soft));
const leaf = (K, month, day, large) => Column(M.width(large ? 72 : 44).clip(RoundedCornerShape(large ? 16 : 10)).background(K.paper), { horizontalAlignment: Alignment.CenterHorizontally }, Box(M.fillMaxWidth().background(K.accent).padding({ vertical: large ? 4 : 1 }), { contentAlignment: Alignment.Center }, say(month, large ? 15 : 13, FontWeight.SemiBold, K.onAccent)), say(day, large ? 34 : 15, FontWeight.Bold, K.onMate, M.padding({ vertical: large ? 6 : 4 })));
const DAY = 86400000;
const dayAt = (year, month, day) => Date.UTC(year, month - 1, day) / DAY;
const FORMATS = new Map(), formatOf = (locale, options) => { const key = locale + JSON.stringify(options); if (!FORMATS.has(key)) FORMATS.set(key, new Intl.DateTimeFormat(locale, options)); return FORMATS.get(key); };
const dayOf = (when, zone) => {
  if (typeof when === "string" && /^\d{4}-\d{2}-\d{2}([T ][\d:.]+)?$/.test(when)) return dayAt(+when.slice(0, 4), +when.slice(5, 7), +when.slice(8, 10));
  if (typeof when === "number" && Math.abs(when) < 1e7) return when;
  const date = new Date(typeof when === "number" && when >= 1e9 && when < 4e9 ? when * 1000 : when ?? NaN), p = {};
  if (isNaN(date)) return NaN;
  for (const { type, value } of formatOf("en-US", { timeZone: zone, year: "numeric", month: "numeric", day: "numeric" }).formatToParts(date)) p[type] = +value;
  return dayAt(p.year, p.month, p.day);
};
const partsOf = day => { const d = new Date(day * DAY); return { year: d.getUTCFullYear(), month: d.getUTCMonth() + 1, n: d.getUTCDate(), weekday: d.getUTCDay() }; };
const daysFrom = (first, n) => Array.from({ length: n }, (_, i) => first + i);
const midnights = (now, n = 3) => Array.from({ length: n }, (_, i) => { const d = new Date(now); return { at: new Date(d.getFullYear(), d.getMonth(), d.getDate() + i + 1).getTime() + 1000, state: {} }; });
const weekOf = (day, firstWeekday = 0) => daysFrom(day - (partsOf(day).weekday - firstWeekday + 7) % 7, 7);
const weekNumber = day => { const thursday = day - (partsOf(day).weekday + 6) % 7 + 3; return 1 + Math.floor((thursday - dayAt(partsOf(thursday).year, 1, 1)) / 7); };
const monthGrid = (year, month, firstWeekday = 0) => { const first = weekOf(dayAt(year, month, 1), firstWeekday)[0], weeks = Math.ceil((dayAt(year, month + 1, 1) - first) / 7); return Array.from({ length: weeks }, (_, w) => daysFrom(first + w * 7, 7).map(day => ({ day, n: partsOf(day).n, inMonth: partsOf(day).month === (month + 11) % 12 + 1 }))); };

// The largest hero size at which "23:59" fits the room.
const clockSize = (room, most = 48) => [48, 34, 28, 20].find(s => s <= most && s * 3.1 <= room) ?? 20;
const clock = (room, most, h12 = "h:mm", h24 = "HH:mm") => TextClock({ format12Hour: h12, format24Hour: h24, fontSize: clockSize(room, most), fontWeight: Bold, color: K.ink });

widget = {
  initialState: {},
  refreshMinutes: 720,
  timeline(ctx) { return midnights(ctx.now); },   // a new date at each midnight
  render(ctx) {
    const W = ctx.width, H = ctx.height, f = ctx.size, E = edge(ctx), today = dayOf(ctx.now, ctx.timeZone), p = partsOf(today);
    const short = MONTHS[p.month - 1].slice(0, 3).toUpperCase(), weekday = DAYS[p.weekday];
    const root = (...parts) => Surface({ color: K.ground, contentColor: K.ink }, Column(M.fillMaxSize().padding(E), parts));
    const head = label(K, "Sagat", "clock");
    const day = (size, gap = 4) => Column({ verticalArrangement: Arrangement.spacedBy(gap) }, say(weekday, size, SemiBold, K.ink), say(MONTHS[p.month - 1] + " " + p.year, 15, Normal, K.soft, M, { maxLines: 2 }));

    // Wide on its side: 1 row, the time and the leaf with its weekday.
    if (f === "wide" && H < 160) return Surface({ color: K.ground, contentColor: K.ink }, Row(M.fillMaxSize().padding({ horizontal: E }), { verticalAlignment: Alignment.CenterVertically, horizontalArrangement: Arrangement.spacedBy(16) },
      Box(M.weight(1), clock(W - 2 * E - 76, 48)),
      Column({ horizontalAlignment: Alignment.CenterHorizontally, verticalArrangement: Arrangement.spacedBy(4) }, leaf(K, short, p.n, false), say(weekday, 13, SemiBold, K.ink))));

    if (f === "small") {
      const side = W - 2 * E >= 44 + 8 + weekday.length * 0.55 * 13 + 4;
      const foot = side ? Row({ verticalAlignment: Alignment.CenterVertically, horizontalArrangement: Arrangement.spacedBy(8) }, leaf(K, short, p.n, false), Column({ verticalArrangement: Arrangement.spacedBy(4) }, say(weekday, 13, SemiBold, K.ink), say(p.year, 13, Normal, K.soft)))
        : Column({ verticalArrangement: Arrangement.spacedBy(4) }, leaf(K, short, p.n, false), say(weekday, 13, SemiBold, K.ink));
      const fit = [48, 34, 28, 20].find(s => s * 1.17 <= H - 2 * E - 22 - (side ? 47 : 66)) ?? 20;
      return root(head, Spacer(M.height(4)), clock(W - 2 * E, fit), Spacer(M.weight(1)), foot);
    }

    if (f === "wide") return root(Row(M.fillMaxSize(), { horizontalArrangement: Arrangement.spacedBy(16) },
      Column(M.weight(1).fillMaxHeight(), head, Spacer(M.height(4)), clock(W - 2 * E - 88), Spacer(M.weight(1)), day(H >= 180 ? 17 : 15)),
      leaf(K, short, p.n, true)));

    // Tall: the time on top, the days of this week where there is room, the leaf and the day at the foot.
    if (f === "tall") {
      const side = W - 2 * E >= 72 + 12 + 8 * 0.55 * 17 + 8, cs = clockSize(W - 2 * E), left = H - 2 * E - 22 - cs * 1.17 - 24 - (side ? 78 : 152), listed = left >= 7 * 18;
      const facts = listed ? say(MONTHS[p.month - 1] + " " + p.year, 15, Normal, K.soft, M, { maxLines: 2 }) : day(17, 6);   // the list names the weekday already
      const foot = side ? Row({ horizontalArrangement: Arrangement.spacedBy(12), verticalAlignment: Alignment.CenterVertically }, leaf(K, short, p.n, true), facts)
        : Column(leaf(K, short, p.n, true), Spacer(M.height(12)), facts);
      const week = weekOf(today, 1).map((d, i) => { const now = d === today, q = partsOf(d), ink = now ? K.onAccent : d < today ? K.muted : K.ink;
        return Box(M.fillMaxWidth().weight(1), { contentAlignment: Alignment.CenterStart }, Row(M.fillMaxWidth().background(now ? K.accent : K.ground, CircleShape).padding({ horizontal: 10, vertical: 2 }), { verticalAlignment: Alignment.CenterVertically },
          say(W - 2 * E - 20 >= 90 ? DAYS[q.weekday] : HEADS[(q.weekday + 6) % 7], 15, now ? Bold : Normal, ink, M.weight(1)), say(q.n, 15, now ? Bold : Normal, ink))); });
      return root(head, Spacer(M.height(4)), clock(W - 2 * E), Spacer(M.height(12)), listed ? Column(M.fillMaxWidth().weight(1), week) : Spacer(M.weight(1)), Spacer(M.height(12)), foot);
    }

    // Large: the time and the leaf on top, the month as a grid under them, today lit. Where the grid has no room: this week alone.
    const all = monthGrid(p.year, p.month, 1), topH = 22 + 56 + 8 + 20, rowH = (H - 2 * E - topH - 16) / (all.length + 1), weeks = rowH >= 26 ? all : all.filter(w => w.some(c => c.day === today)), dot = 26;
    const cw = (W - 2 * E) / 7, mid = { textAlign: TextAlign.Center }, nw = M.width(26);
    const slot = node => Box(M.width(cw).fillMaxHeight(), { contentAlignment: Alignment.Center }, node);
    const cell = c => slot(!c.inMonth ? null : c.day === today ? Box(M.size(dot).background(K.accent, CircleShape), { contentAlignment: Alignment.Center }, say(c.n, 15, Bold, K.onAccent)) : say(c.n, 15, Normal, c.day < today ? K.muted : K.ink, nw, mid));
    const grid = Column(M.fillMaxWidth().weight(1),
      Row(M.fillMaxWidth().weight(1), HEADS.map(h => slot(say(h, 15, SemiBold, K.soft, nw, mid)))),
      weeks.map(w => Row(M.fillMaxWidth().weight(1), w.map(cell))));
    return root(
      Row(M.fillMaxWidth(), { horizontalArrangement: Arrangement.spacedBy(16) },
        Column(M.weight(1), head, Spacer(M.height(4)), clock(W - 2 * E - 88), Spacer(M.height(8)), say(weekday, 17, SemiBold, K.ink)),
        leaf(K, short, p.n, true)),
      Spacer(M.height(16)), grid);
  },
};
