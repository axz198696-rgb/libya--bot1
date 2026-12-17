package ly.libyabot.botlibya;

import java.io.UnsupportedEncodingException;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.util.*;

/** Numbered room posts with heart / like / dislike reactions, saved through a Store. */
final class PostBoard {
    private static final int MAX_POSTS = 100;
    private static final String LINE = "✦━━━━📝━━━━✦";

    private static final class Post {
        int id;
        String author, text;
        final Map<String, String> reactions = new LinkedHashMap<>(); // user -> H, L or D
    }

    private final BotBrain.Store store;
    private final List<Post> posts = new ArrayList<>();
    private int nextId = 1;

    PostBoard(BotBrain.Store store) {
        this.store = store;
        String saved = store == null ? null : store.load();
        if (saved == null || saved.isEmpty()) return;
        for (String line : saved.split("\n")) {
            String[] f = line.split("\t", -1);
            try {
                if (f[0].equals("next")) { nextId = Integer.parseInt(f[1]); continue; }
                Post p = new Post();
                p.id = Integer.parseInt(f[0]);
                p.author = dec(f[1]);
                p.text = dec(f[2]);
                for (String r : f[3].split(",")) {
                    int i = r.lastIndexOf('=');
                    if (i > 0) p.reactions.put(dec(r.substring(0, i)), r.substring(i + 1));
                }
                posts.add(p);
                nextId = Math.max(nextId, p.id + 1);
            } catch (RuntimeException ignored) { }
        }
    }

    String publish(String author, String text) {
        Post p = new Post();
        p.id = nextId++;
        p.author = author;
        p.text = text.length() > 500 ? text.substring(0, 500) : text;
        posts.add(p);
        while (posts.size() > MAX_POSTS) posts.remove(0);
        save();
        return LINE + "\nمنشور #" + p.id + " من " + author + "\n" + p.text + "\n" + counts(p)
                + "\nللتفاعل اكتب: قلب " + p.id + " | اعجبني " + p.id + " | ما اعجبني " + p.id + "\n" + LINE;
    }

    /** Returns a reply if the message is a post command, otherwise null. */
    String handle(String user, String message, boolean canManage) {
        String m = BotBrain.norm(message).replaceAll("[!.؟?،,~]+$", "").trim();
        if (m.isEmpty() || m.length() > 30) return null;

        String kind = null;
        String rest = null;
        String[][] words = {{"H", "قلب"}, {"L", "اعجبني"}, {"D", "ما اعجبني"}, {"D", "مااعجبني"}, {"D", "لم يعجبني"}};
        for (String[] w : words) {
            if (m.equals(w[1]) || m.startsWith(w[1] + " ")) { kind = w[0]; rest = m.substring(w[1].length()).trim(); break; }
        }
        if (kind != null) return react(user, kind, id(rest));

        if (m.equals("منشور") || m.startsWith("منشور ")) return show(id(m.length() > 6 ? m.substring(6).trim() : ""));
        if (m.equals("المنشورات")) return list();
        if (m.startsWith("حذف منشور")) {
            Integer id = id(m.substring(9).trim());
            if (!canManage) return "عذراً، حذف المنشورات للمالك أو المتحكمين فقط.";
            if (id == null) return "اكتب: حذف منشور 12";
            Post p = find(id);
            if (p == null) return "المنشور رقم " + id + " غير موجود.";
            posts.remove(p);
            save();
            return "🗑️ تم حذف المنشور #" + id;
        }
        return null;
    }

    private String react(String user, String kind, Integer id) {
        Post p = id == null ? (posts.isEmpty() ? null : posts.get(posts.size() - 1)) : find(id);
        if (p == null) return posts.isEmpty() ? "لا توجد منشورات بعد." : "المنشور رقم " + id + " غير موجود.";
        String key = user.toLowerCase(Locale.ROOT);
        String old = p.reactions.get(key);
        if (kind.equals(old)) return "ℹ️ " + user + "، تفاعلك مسجل مسبقاً على المنشور #" + p.id;
        p.reactions.put(key, kind);
        save();
        String icon = kind.equals("H") ? "❤️" : kind.equals("L") ? "👍" : "👎";
        return icon + " " + user + (old == null ? " تفاعل مع" : " غيّر تفاعله على") + " المنشور #" + p.id
                + " (" + p.author + ")\n" + counts(p);
    }

    private String show(Integer id) {
        Post p = id == null ? (posts.isEmpty() ? null : posts.get(posts.size() - 1)) : find(id);
        if (p == null) return posts.isEmpty() ? "لا توجد منشورات بعد." : "المنشور رقم " + id + " غير موجود.";
        return "📝 منشور #" + p.id + " من " + p.author + "\n" + p.text + "\n" + counts(p);
    }

    private String list() {
        if (posts.isEmpty()) return "لا توجد منشورات بعد.";
        StringBuilder sb = new StringBuilder("📚 آخر المنشورات:");
        for (int i = Math.max(0, posts.size() - 5); i < posts.size(); i++) {
            Post p = posts.get(i);
            String t = p.text.replace('\n', ' ');
            sb.append("\n#").append(p.id).append(" ").append(p.author).append(": ")
              .append(t.length() > 40 ? t.substring(0, 40) + "…" : t).append("  ").append(counts(p));
        }
        return sb.toString();
    }

    private static String counts(Post p) {
        int h = 0, l = 0, d = 0;
        for (String r : p.reactions.values()) {
            if (r.equals("H")) h++; else if (r.equals("L")) l++; else d++;
        }
        return "❤️ " + h + "   👍 " + l + "   👎 " + d;
    }

    private Post find(int id) {
        for (Post p : posts) if (p.id == id) return p;
        return null;
    }

    private static Integer id(String s) {
        if (s == null) return null;
        String t = s.replace("#", "").trim();
        for (char c = '٠'; c <= '٩'; c++) t = t.replace(c, (char) ('0' + (c - '٠')));
        return t.matches("\\d{1,6}") ? Integer.valueOf(t) : null;
    }

    private void save() {
        if (store == null) return;
        StringBuilder sb = new StringBuilder("next\t").append(nextId).append('\n');
        for (Post p : posts) {
            StringBuilder r = new StringBuilder();
            for (Map.Entry<String, String> e : p.reactions.entrySet()) {
                if (r.length() > 0) r.append(',');
                r.append(enc(e.getKey())).append('=').append(e.getValue());
            }
            sb.append(p.id).append('\t').append(enc(p.author)).append('\t').append(enc(p.text))
              .append('\t').append(r).append('\n');
        }
        store.save(sb.toString());
    }

    private static String enc(String s) {
        try { return URLEncoder.encode(s, "UTF-8"); } catch (UnsupportedEncodingException e) { throw new IllegalStateException(e); }
    }

    private static String dec(String s) {
        try { return URLDecoder.decode(s, "UTF-8"); } catch (UnsupportedEncodingException e) { throw new IllegalStateException(e); }
    }
}
