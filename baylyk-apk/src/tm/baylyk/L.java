package tm.baylyk;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The language of the screen. The game speaks Russian inside; t() turns a finished text into Turkmen just before it is shown,
 * so the word order is free and saved games, cards and the event list change language at once.
 * The pairs are in {@link Tk}: whole texts, or patterns with holes: # a number or a sum, * any text, itself translated.
 */
final class L {
    private L() {
    }

    static boolean tk;

    private static final class Rule {
        final Pattern pattern;
        final String must, to;
        final int weight;

        Rule(String from, String to) {
            StringBuilder p = new StringBuilder(), piece = new StringBuilder();
            String longest = "";
            int w = 0;
            for (int i = 0; i <= from.length(); i++) {
                char c = i < from.length() ? from.charAt(i) : 0;
                if (c == '#' || c == '*' || c == 0) {
                    if (piece.length() > 0) p.append(Pattern.quote(piece.toString()));
                    if (piece.length() > longest.length()) longest = piece.toString();
                    w += piece.length();
                    piece.setLength(0);
                    if (c == '#') p.append(NUMBER);
                    if (c == '*') p.append("(.+?)");
                } else {
                    piece.append(c);
                }
            }
            pattern = Pattern.compile(p.toString());
            must = longest;
            weight = w;
            this.to = to;
        }
    }

    private static final String NUMBER = "([+−]?\\$?[0-9][0-9.,\u00a0\u202f]*(?: TMT| ₽| €|%)?)";
    private static final Pattern CYRILLIC = Pattern.compile("[А-Яа-яЁё]"), LEAD = Pattern.compile("^([^\\p{L}\\p{N}«+−$]+)(.+)$", Pattern.DOTALL);
    private static final Map<String, String> WHOLE = new HashMap<String, String>(), CACHE = new HashMap<String, String>();
    private static final List<Rule> RULES = new ArrayList<Rule>();

    private static void load() {
        for (int i = 0; i + 1 < Tk.PAIRS.length; i += 2) {
            String from = Tk.PAIRS[i], to = Tk.PAIRS[i + 1];
            if (from.indexOf('#') < 0 && from.indexOf('*') < 0) WHOLE.put(from, to);
            else RULES.add(new Rule(from, to));
        }
        Collections.sort(RULES, new Comparator<Rule>() {
            public int compare(Rule a, Rule b) {
                return b.weight - a.weight;
            }
        });
    }

    /** The text in the chosen language. What has no translation, such as a job the person typed, stays as it is. */
    static String t(String s) {
        if (!tk || s == null || !CYRILLIC.matcher(s).find()) return s;
        if (WHOLE.isEmpty()) load();
        String known = CACHE.get(s);
        if (known != null) return known;
        String out = turn(s);
        if (CACHE.size() > 3000) CACHE.clear();
        CACHE.put(s, out);
        return out;
    }

    /** How much Russian is left in it. */
    private static int left(String s) {
        int n = 0;
        for (int i = 0; i < s.length(); i++) if (s.charAt(i) >= '\u0400' && s.charAt(i) <= '\u04ff') n++;
        return n;
    }

    /** The better of two translations: the one with less Russian left; the first if they are equal. */
    private static String better(String a, String b) {
        return a == null || (b != null && left(b) < left(a)) ? b : a;
    }

    private static String turn(String s) {
        int line = s.indexOf('\n');
        if (line >= 0) return t(s.substring(0, line)) + "\n" + t(s.substring(line + 1));
        String best = match(s);
        if (best != null && left(best) == 0) return best;
        Matcher lead = LEAD.matcher(s);
        if (lead.matches()) return better(best, lead.group(1) + t(lead.group(2)));
        // Several sentences: a known beginning, the longest first, and then the rest.
        for (int i = s.length() - 2; i > 0; i--) {
            if (s.charAt(i) != ' ') continue;
            char b = s.charAt(i - 1);
            boolean dot = b == '·' && i > 2;
            if (!dot && b != '.' && b != '!' && b != '?' && b != ':' && b != ';') continue;
            String head = match(dot ? s.substring(0, i - 2) : s.substring(0, i));
            if (head == null && b == '.' && (head = match(s.substring(0, i - 1))) != null) head += "."; // a title put before a text
            if (head == null) continue;
            best = better(best, head + (dot ? " · " : " ") + t(s.substring(i + 1)));
            if (left(best) == 0) break;
        }
        return best == null ? s : best;
    }

    /** A whole text or one pattern, or null. A text that was put in small letters is looked up with a capital. */
    private static String match(String s) {
        if (!CYRILLIC.matcher(s).find()) return s;
        String w = WHOLE.get(s);
        if (w != null) return w;
        if (Character.isLowerCase(s.charAt(0))) {
            w = WHOLE.get(Character.toUpperCase(s.charAt(0)) + s.substring(1));
            if (w != null) return Character.toLowerCase(w.charAt(0)) + w.substring(1);
        }
        String best = null;
        for (Rule r : RULES) {
            if (!s.contains(r.must)) continue;
            Matcher m = r.pattern.matcher(s);
            if (!m.matches()) continue;
            String out = r.to;
            for (int g = 1; g <= m.groupCount(); g++) out = out.replace("{" + g + "}", t(m.group(g)));
            best = better(best, out); // a name typed in Russian may stay in it
            if (left(best) == 0) break;
        }
        return best;
    }
}
