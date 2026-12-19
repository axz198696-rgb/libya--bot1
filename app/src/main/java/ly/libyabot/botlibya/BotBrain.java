package ly.libyabot.botlibya;

import java.math.BigDecimal;
import java.math.MathContext;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.concurrent.*;

/** Room features: protection, games, quiz, points, auto replies. Runs on the client's worker thread. */
final class BotBrain {
    interface Out {
        void room(String text);
        void dm(String to, String text);
        void kick(String user);
        void ban(String user);
        void image(String url);
    }

    interface Store {
        String load();
        void save(String data);
    }

    static final class Config {
        String farewell = "", dmReply = "", badWords = "", autoReplies = "", announce = "", special = "";
        boolean specialPhoto = true;
        int announceMinutes = 0;
    }

    private static final String HELP = "🤖 أوامر البوت (بدون رموز):\n"
            + "🎮 الألعاب: مسابقة | خمن | حروف | تحدي اسم | نرد | عملة | حظ\n"
            + "🕹️ ألعاب الغرفة: ألعاب | حرب القبائل | القناص | مافيا | مبارزة | آخر الناجين | البحث عن الكنز | المزاد | ملك الغرفة | تحدي المعلومات | المحقق السري | اقتحام القلعة | الخائن\n"
            + "🎉 الترفيه: نكتة | حكمة | انا | ذكائي | جمالي | حظي | قوتي\n"
            + "⭐ النقاط: نقاط | بطاقتي | بطاقة اسم | المتصدرين\n"
            + "🛠️ أخرى: وقت | احسب 2+3*4 | مساعدة\n"
            + "👮 للمشرفين: طرد اسم | حظر اسم";

    private static final String[][] QUIZ = {
        {"ما عاصمة ليبيا؟", "طرابلس"},
        {"ما العملة الرسمية في ليبيا؟", "الدينار", "دينار"},
        {"ما أكبر دولة عربية مساحة؟", "الجزائر"},
        {"ما أطول نهر في العالم؟", "النيل"},
        {"ما أكبر كوكب في المجموعة الشمسية؟", "المشتري"},
        {"كم عدد ألوان قوس قزح؟", "7", "سبعة", "سبع"},
        {"ما أكبر صحراء حارة في العالم؟", "الصحراء الكبرى", "الصحراء الكبري"},
        {"ما عاصمة مصر؟", "القاهرة"},
        {"ما ناتج 12 × 12؟", "144"},
        {"ما الحيوان الملقب بملك الغابة؟", "الاسد", "أسد"},
        {"ما عاصمة تونس؟", "تونس"},
        {"في أي شهر هجري يصوم المسلمون؟", "رمضان"},
        {"كم عدد أيام الأسبوع؟", "7", "سبعة", "سبع"},
        {"ما أصغر قارة مساحة؟", "استراليا", "اوقيانوسيا"},
    };
    private static final String[] JOKES = {
        "قال المعلم: ما أسرع وسيلة نقل؟ قال الطالب: الشائعة يا أستاذ! 😄",
        "قال الأب لابنه: كيف الامتحانات؟ قال: ممتاز، ستفاجأ بالنتيجة. وفوجئ فعلاً 😅",
        "المريض: يا دكتور أنساني النسيان. الدكتور: ومنذ متى؟ المريض: منذ متى ماذا؟ 🤭",
        "سألوا كسولاً: ما هوايتك؟ قال: النوم، وأتدرب عليها يومياً 😴",
        "قال طالب لصديقه: أصعب مادة هي التي ينام فيها الواحد يوم الشرح 😂",
    };
    private static final String[] HIKMA = {
        "الصبر مفتاح الفرج 🌹", "من جدّ وجد ومن زرع حصد 🌱", "الوقت كالسيف إن لم تقطعه قطعك ⏳",
        "خير الكلام ما قلّ ودلّ ✨", "ما خاب من استشار 🤝", "الجار قبل الدار والرفيق قبل الطريق 🏡",
        "العلم في الصغر كالنقش على الحجر 📚",
    };
    private static final String[] LUCK = {
        "حظك اليوم ممتاز 🍀", "يوم عادي، لا تتعجل ☕", "فرصة جميلة قادمة، انتبه لها 🌟",
        "ابتسم وسيمشي كل شيء 😊", "الصبر اليوم أفضل من العجلة 🐢",
    };

    private final Out out;
    private final Store store;
    private final ScheduledExecutorService worker;
    private final String self;
    private final Config cfg;
    private final Random rnd = new Random();
    private final Map<String, String> members = new LinkedHashMap<>();
    private final Map<String, Integer> points = new HashMap<>();
    private final Map<String, Integer> strikes = new HashMap<>();
    private final Map<String, Long> cooldown = new HashMap<>();
    private int quiz = -1;
    private long quizId;
    private int secret;
    private String scrWord = null, scrShown = "";
    private long scrId;
    private String pendA, pendB, duelA, duelB, duelAnswer;
    private long pendId, duelId;
    private boolean duelOn;
    private ScheduledFuture<?> announceTask;
    private final GameHub games;
    private boolean warGameActive;

    BotBrain(Config cfg, Store store, Out out, ScheduledExecutorService worker, String self) {
        this.cfg = cfg;
        this.store = store;
        this.out = out;
        this.worker = worker;
        this.self = self;
        String saved = store == null ? null : store.load();
        if (saved != null) {
            for (String line : saved.split("\n")) {
                int i = line.lastIndexOf('\t');
                if (i > 0) {
                    try { points.put(line.substring(0, i), Integer.parseInt(line.substring(i + 1).trim())); }
                    catch (NumberFormatException ignored) { }
                }
            }
        }
        this.games = new GameHub(new GameHub.Out() {
            @Override public void room(String text) { out.room(text); }
            @Override public void dm(String user, String text) { out.dm(user, text); }
        }, new GameHub.Points() {
            @Override public int get(String user) { return BotBrain.this.get(user); }
            @Override public void change(String user, int amount) { BotBrain.this.add(user, amount); }
        }, worker);
    }

    // ---- events ----

    /** Returns true if the message was handled (so no other reply is sent). */
    boolean onRoomText(String from, String role, String text) {
        String t = text == null ? "" : text.trim();
        if (t.isEmpty()) return false;
        boolean admin = isAdmin(role);
        if (!admin && hasBadWord(t)) { strike(from); return true; }
        // Only the first room game (Tribal War) is enabled during the stability test.
        String gameText = norm(t);
        boolean startWar = gameText.equals("حرب") || gameText.equals("حرب القبائل")
                || gameText.equals("ابدأ حرب القبائل");
        boolean warAction = gameText.startsWith("فريق احمر") || gameText.startsWith("فريق ازرق")
                || gameText.equals("هجوم") || gameText.equals("دفاع") || gameText.equals("انهاء الحرب");
        if (startWar || (warGameActive && warAction)) {
            try {
                boolean handled = games.onText(from, t);
                if (handled && startWar) warGameActive = true;
                if (handled && gameText.equals("انهاء الحرب")) warGameActive = false;
                if (handled) return true;
            } catch (RuntimeException gameError) {
                // A game failure must never escape into the Talkinchat receive loop.
                if (startWar) warGameActive = false;
                return true;
            }
        }
        if (isCommandMessage(t)) return command(from, admin, t);
        if (secret > 0 && t.matches("\\d{1,3}")) { guess(from, Integer.parseInt(t)); return true; }
        if (pendB != null && from.equalsIgnoreCase(pendB)) {
            String k = norm(t).replaceAll("^!", "").replaceAll("[!.؟?،,~\\s]+$", "");
            if (k.equals("قبول") || k.equals("اقبل") || k.equals("موافق") || k.equals("accept")) { startDuel(); return true; }
            if (k.equals("رفض") || k.equals("ارفض") || k.equals("decline")) { declineDuel(); return true; }
        }
        if (duelOn && checkDuel(from, t)) return true;
        if (scrWord != null && checkScramble(from, t)) return true;
        if (quiz >= 0 && checkQuiz(from, t)) return true;
        remember(from);
        if (funGame(from, t)) return true;
        return autoReply(from, t);
    }

    // ---- room members (for the "who is your match" games) ----

    void setMembers(List<String> names) {
        for (String n : names) remember(n);
    }

    void onJoin(String name) { remember(name); }

    private void remember(String name) {
        if (name != null && !name.isEmpty() && !name.equalsIgnoreCase(self))
            members.put(name.toLowerCase(Locale.ROOT), name);
    }

    void onLeave(String name) {
        members.remove(name.toLowerCase(Locale.ROOT));
        if (!cfg.farewell.trim().isEmpty()) out.room(cfg.farewell.replace("{name}", name));
    }

    void onDm(String from, String text) {
        if (cfg.dmReply.trim().isEmpty() || from.equalsIgnoreCase(self)) return;
        if (!cool("dm:" + from.toLowerCase(Locale.ROOT), 10 * 60_000L)) return;
        out.dm(from, cfg.dmReply.replace("{name}", from));
    }

    void startAnnounce() {
        stopAnnounce();
        int m = cfg.announceMinutes;
        if (m <= 0) return;
        m = Math.max(m, 5); // keep it from becoming spam
        announceTask = worker.scheduleWithFixedDelay(new Runnable() {
            @Override public void run() {
                try {
                    String t = cfg.announce.trim();
                    out.room(t.isEmpty() ? "💡 " + pick(HIKMA) : t);
                } catch (RuntimeException ignored) { }
            }
        }, m, m, TimeUnit.MINUTES);
    }

    void stopAnnounce() {
        if (announceTask != null) announceTask.cancel(false);
        announceTask = null;
    }

    /** Commands that make sense in a private chat. Returns the reply, or null if not a command. */
    String dmCommand(String from, String t) {
        String[] parsed = parseCommand(t);
        String cmd = canonicalCommand(parsed[0]);
        String arg = parsed[1];
        switch (cmd) {
            case "!time": return libyaTime();
            case "!calc": return calc(arg);
            case "!joke": return pick(JOKES);
            case "!hikma": return "💡 " + pick(HIKMA);
            case "!luck": return "🔮 " + pick(LUCK);
            case "!dice": return "🎲 " + (1 + rnd.nextInt(6));
            case "!coin": return "🪙 " + (rnd.nextBoolean() ? "صورة" : "كتابة");
            case "!points": return "⭐ لديك " + get(from) + " نقطة";
            case "!card":
            case "!بطاقتي": return cardText(from);
            case "!top": return top();
            default: return null;
        }
    }

    // ---- commands ----

    // Arabic command aliases. English !commands remain supported for compatibility.
    private static boolean isCommandMessage(String text) {
        String[] p = parseCommand(text);
        String c = p[0];
        if (c.startsWith("!")) return true;
        switch (c) {
            case "مساعدة": case "الاوامر": case "الأوامر":
            case "نرد": case "رمي": case "عملة": case "حظ":
            case "نكتة": case "حكمة": case "وقت": case "احسب":
            case "المتصدرين": case "نقاط": case "خمن": case "تخمين":
            case "مسابقة": case "سؤال": case "تخطي": case "حروف": case "رتب":
            case "تحدي": case "قبول": case "اقبل": case "رفض": case "ارفض":
            case "بطاقتي": case "بطاقة": case "طرد": case "حظر":
                return true;
            default: return false;
        }
    }

    private static String[] parseCommand(String text) {
        String t = text == null ? "" : text.trim();
        String lower = t.toLowerCase(Locale.ROOT);
        if (lower.startsWith("فك حظر ")) return new String[]{"فك حظر", t.substring(7).trim()};
        int sp = t.indexOf(' ');
        return new String[]{(sp < 0 ? t : t.substring(0, sp)).toLowerCase(Locale.ROOT),
                sp < 0 ? "" : t.substring(sp + 1).trim()};
    }

    private static String canonicalCommand(String command) {
        switch (command) {
            case "مساعدة": case "الاوامر": case "الأوامر": return "!help";
            case "نرد": case "رمي": return "!dice";
            case "عملة": return "!coin";
            case "حظ": return "!luck";
            case "نكتة": return "!joke";
            case "حكمة": return "!hikma";
            case "وقت": return "!time";
            case "احسب": return "!calc";
            case "المتصدرين": return "!top";
            case "نقاط": return "!points";
            case "خمن": case "تخمين": return "!guess";
            case "مسابقة": case "سؤال": return "!quiz";
            case "تخطي": return "!skip";
            case "حروف": case "رتب": return "!scramble";
            case "تحدي": return "!duel";
            case "قبول": case "اقبل": return "!accept";
            case "رفض": case "ارفض": return "!decline";
            case "بطاقتي": return "!card";
            case "بطاقة": return "!بطاقة";
            case "طرد": return "!kick";
            case "حظر": return "!ban";
            default: return command;
        }
    }


    private boolean command(String from, boolean admin, String t) {
        String[] parsed = parseCommand(t);
        String cmd = canonicalCommand(parsed[0]);
        String arg = parsed[1];
        switch (cmd) {
            case "!help": out.room(HELP); return true;
            case "!dice": out.room("🎲 " + from + " رمى النرد: " + (1 + rnd.nextInt(6))); return true;
            case "!coin": out.room("🪙 " + from + ": " + (rnd.nextBoolean() ? "صورة" : "كتابة")); return true;
            case "!luck": out.room("🔮 " + from + "، " + pick(LUCK)); return true;
            case "!joke": out.room(pick(JOKES)); return true;
            case "!hikma": out.room("💡 " + pick(HIKMA)); return true;
            case "!time": out.room(libyaTime()); return true;
            case "!top": out.room(top()); return true;
            case "!points": out.room("⭐ " + from + " لديك " + get(from) + " نقطة"); return true;
            case "!calc": out.room(calc(arg)); return true;
            case "!guess":
                if (secret == 0) secret = 1 + rnd.nextInt(100);
                out.room("🔢 خمّنوا رقماً من 1 إلى 100، اكتبوا الرقم فقط!");
                return true;
            case "!quiz": startQuiz(); return true;
            case "!skip":
                if (quiz >= 0) { out.room("⏭️ الإجابة: " + QUIZ[quiz][1]); quiz = -1; }
                else if (scrWord != null) { out.room("⏭️ الكلمة: " + scrWord); scrWord = null; }
                return true;
            case "!حروف":
            case "!scramble": startScramble(); return true;
            case "!تحدي":
            case "!duel": challenge(from, arg); return true;
            case "!قبول":
            case "!accept":
                if (pendB != null && from.equalsIgnoreCase(pendB)) startDuel();
                return true;
            case "!رفض":
                if (pendB != null && from.equalsIgnoreCase(pendB)) declineDuel();
                return true;
            case "!بطاقتي":
            case "!card": out.room(cardText(from)); return true;
            case "!بطاقة": out.room(cardText(arg.isEmpty() ? from : arg.replaceFirst("^@", "").split("\\s+")[0])); return true;
            case "!kick":
            case "!ban":
                if (!admin) return true;
                String target = arg.trim().replaceFirst("^@", "").split("\\s+")[0];
                if (target.isEmpty() || target.equalsIgnoreCase(self)) {
                    out.room("اكتب الأمر ثم اسم العضو، مثال: " + (cmd.equals("!kick") ? "طرد محمد" : "حظر محمد"));
                    return true;
                }
                if (cmd.equals("!kick")) out.kick(target); else out.ban(target);
                out.room("✅ تم تنفيذ " + (cmd.equals("!kick") ? "الطرد" : "الحظر") + " على " + target);
                return true;
            default: return false;
        }
    }

    // ---- protection and replies ----

    private boolean hasBadWord(String t) {
        String n = norm(t);
        for (String w : cfg.badWords.split("[,\n،]")) {
            String x = norm(w);
            if (!x.isEmpty() && n.contains(x)) return true;
        }
        return false;
    }

    private void strike(String from) {
        String key = from.toLowerCase(Locale.ROOT);
        int n = strikes.containsKey(key) ? strikes.get(key) + 1 : 1;
        if (n >= 3) {
            strikes.remove(key);
            out.room("🚫 " + from + " تم طرده بسبب تكرار الكلمات الممنوعة");
            out.kick(from);
        } else {
            strikes.put(key, n);
            out.room("⚠️ " + from + " هذه الكلمة ممنوعة هنا (تحذير " + n + "/3)");
        }
    }

    private boolean autoReply(String from, String t) {
        String n = norm(t);
        for (String line : cfg.autoReplies.split("\n")) {
            int i = line.indexOf('=');
            if (i <= 0) continue;
            String key = norm(line.substring(0, i));
            String reply = line.substring(i + 1).trim();
            if (!key.isEmpty() && !reply.isEmpty() && n.contains(key) && cool("ar:" + key, 20_000L)) {
                out.room(reply.replace("{name}", from));
                return true;
            }
        }
        return false;
    }

    // ---- games ----

    private void startQuiz() {
        if (quiz < 0) {
            quiz = rnd.nextInt(QUIZ.length);
            final long id = ++quizId;
            worker.schedule(new Runnable() {
                @Override public void run() {
                    if (quiz >= 0 && quizId == id) {
                        out.room("⌛ انتهى الوقت، الإجابة: " + QUIZ[quiz][1]);
                        quiz = -1;
                    }
                }
            }, 60, TimeUnit.SECONDS);
        }
        out.room("❓ سؤال: " + QUIZ[quiz][0] + " (60 ثانية)");
    }

    private boolean checkQuiz(String from, String t) {
        String n = stripAl(norm(t));
        for (int i = 1; i < QUIZ[quiz].length; i++) {
            if (n.equals(stripAl(norm(QUIZ[quiz][i])))) {
                add(from, 2);
                out.room("✅ " + from + " أجاب صح! +2 نقطة (المجموع " + get(from) + ")");
                quiz = -1;
                return true;
            }
        }
        return false;
    }

    private void guess(String from, int n) {
        if (n < 1 || n > 100) return;
        if (n == secret) {
            secret = 0;
            add(from, 3);
            out.room("🎉 " + from + " خمّن الرقم " + n + "! +3 نقاط (المجموع " + get(from) + ")");
        } else {
            out.room(n < secret ? "⬆️ الرقم أكبر من " + n : "⬇️ الرقم أصغر من " + n);
        }
    }

    // ---- fun: match percentages and titles ----

    // triggers | what is searched for | percentage label | decoration
    private static final String[][] PAIRS = {
        {"حبيبي|حبيبتي", "حبيبك", "نسبة حبكم", "❤️"},
        {"عشيقي|عشيقتي", "عشيقك", "نسبة عشقكم", "💘"},
        {"خطيبي|خطيبتي", "خطيبك", "نسبة توافقكم", "💍"},
        {"زوجي|زوجتي", "شريك حياتك", "نسبة التفاهم", "💑"},
        {"نصيبي", "نصيبك", "نسبة التوافق", "🍀"},
        {"توأمي|توأم روحي", "توأم روحك", "نسبة التشابه", "✨"},
        {"صديقي|صاحبي|صديقتي", "صديقك المفضل", "نسبة الصداقة", "🤝"},
        {"عدوي", "عدوك اللدود", "نسبة العداء", "⚔️"},
        {"معجبي|كريشي", "معجبك السري", "نسبة الإعجاب", "😍"},
    };
    // trigger | label | minimum percentage | decoration
    private static final String[][] SELF = {
        {"ذكائي", "نسبة ذكائك", "30", "🧠"},
        {"جمالي", "نسبة جمالك", "60", "🌟"},
        {"حظي", "نسبة حظك", "10", "🍀"},
        {"قوتي", "نسبة قوتك", "20", "💪"},
    };
    private static final String[] TITLES = {
        "الدكتور", "المهندس", "الغبي", "الذكي", "الأسطورة", "الشاطر", "النعسان", "الجائع", "المشاغب",
        "الفنان", "الطباخ", "القائد", "البطل", "الحكيم", "الظريف", "الهادي", "الكسول", "المجنون",
        "الطيار", "الملك", "الشيخ", "الأستاذ", "المحامي", "اللاعب", "الشاعر", "الكابتن",
    };
    private static final String[] ME_INTRO = {"حسب فحص البوت أنت", "نتيجة التحليل: أنت", "بعد الدراسة العميقة أنت"};

    private boolean funGame(String from, String t) {
        String key = norm(t).replaceAll("[!.؟?،,~\\s]+$", "");
        if (key.isEmpty() || key.length() > 20) return false;
        if (key.equals("انا")) {
            if (!cool("fun:" + from + ":me", 8000L)) return true;
            String line = "✦━━━━🎭━━━━✦";
            out.room(line + "\n" + from + "\n" + pick(ME_INTRO) + "\n《 " + pick(TITLES) + " 》\n" + line);
            return true;
        }
        for (String[] s : SELF) {
            if (!key.equals(norm(s[0]))) continue;
            if (!cool("fun:" + from + ":" + key, 8000L)) return true;
            int min = Integer.parseInt(s[2]);
            int n = min + rnd.nextInt(101 - min);
            String line = "✦━━━━" + s[3] + "━━━━✦";
            out.room(line + "\n" + from + "\n" + s[1] + " 〈 " + n + "% 〉\n" + bar(n) + "\n" + line);
            return true;
        }
        for (String[] p : PAIRS) {
            boolean hit = false;
            for (String x : p[0].split("\\|")) if (norm(x).equals(key)) hit = true;
            if (!hit) continue;
            if (!cool("fun:" + from + ":" + p[1], 8000L)) return true;
            List<String> others = new ArrayList<>();
            for (String m : members.values()) if (!m.equalsIgnoreCase(from)) others.add(m);
            if (others.isEmpty()) { out.room("👀 " + from + "، لا يوجد أحد غيرك في الغرفة الآن"); return true; }
            int n = 1 + rnd.nextInt(100);
            String line = "✦━━━━" + p[3] + "━━━━✦";
            out.room(line + "\n" + from + "\nجارِ البحث عن " + p[1] + " ...\n" + p[1] + " هو\n《 "
                    + others.get(rnd.nextInt(others.size())) + " 》\n" + p[2] + " 〈 " + n + "% 〉\n" + bar(n) + "\n" + line);
            return true;
        }
        return false;
    }

    private static String bar(int n) {
        int f = Math.round(n / 10f);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 10; i++) sb.append(i < f ? "▰" : "▱");
        return sb.append(' ').append(n).append('%').toString();
    }

    // ---- word scramble ----

    private static final String[] WORDS = {
        "طرابلس", "بنغازي", "مدرسة", "كتاب", "سيارة", "مطار", "صحراء", "حديقة", "مكتبة", "قهوة",
        "تفاحة", "برتقال", "طائرة", "قطار", "هاتف", "حاسوب", "صديق", "عائلة", "رياضة", "ملعب",
        "مدينة", "مسجد", "سفينة", "شجرة", "نافذة", "مفتاح", "ساعة", "دجاجة", "عصفور", "زيتون",
    };

    private void startScramble() {
        if (scrWord == null) {
            scrWord = pick(WORDS);
            scrShown = scramble(scrWord);
            final long id = ++scrId;
            worker.schedule(new Runnable() {
                @Override public void run() {
                    if (scrWord != null && scrId == id) {
                        out.room("⌛ انتهى الوقت، الكلمة: " + scrWord);
                        scrWord = null;
                    }
                }
            }, 60, TimeUnit.SECONDS);
        }
        out.room("🔤 رتّبوا الحروف لتكوين كلمة: 《 " + scrShown + " 》 (60 ثانية)");
    }

    private String scramble(String w) {
        List<String> ch = new ArrayList<>();
        for (int i = 0; i < w.length(); i++) ch.add(String.valueOf(w.charAt(i)));
        for (int k = 0; k < 10; k++) {
            Collections.shuffle(ch, rnd);
            StringBuilder plain = new StringBuilder(), spaced = new StringBuilder();
            for (String c : ch) { plain.append(c); spaced.append(c).append(' '); }
            if (!plain.toString().equals(w)) return spaced.toString().trim();
        }
        return w;
    }

    private boolean checkScramble(String from, String t) {
        if (!stripAl(norm(t)).equals(stripAl(norm(scrWord)))) return false;
        add(from, 2);
        out.room("✅ " + from + " رتّبها صح: " + scrWord + "! +2 نقطة (المجموع " + get(from) + ")");
        scrWord = null;
        return true;
    }

    // ---- duel between two members: the first to answer a quick question wins ----

    private void challenge(String from, String arg) {
        String name = arg.trim().replaceFirst("^@", "").split("\\s+")[0];
        if (name.isEmpty()) { out.room("اكتب: !تحدي اسم_العضو"); return; }
        String target = members.get(name.toLowerCase(Locale.ROOT));
        if (target == null) { out.room("لا أرى العضو " + name + " في الغرفة الآن."); return; }
        if (target.equalsIgnoreCase(from)) { out.room("لا يمكنك تحدّي نفسك 😄"); return; }
        if (duelOn || pendB != null) { out.room("هناك تحدٍّ جارٍ الآن، انتظروا قليلاً."); return; }
        pendA = from;
        pendB = target;
        final long id = ++pendId;
        out.room("⚔️ " + from + " يتحدّى " + target + "! اكتب «قبول» أو «رفض» خلال 30 ثانية.");
        worker.schedule(new Runnable() {
            @Override public void run() {
                if (pendB != null && pendId == id) {
                    out.room("⌛ لم يردّ " + pendB + " على التحدي.");
                    pendA = null;
                    pendB = null;
                }
            }
        }, 30, TimeUnit.SECONDS);
    }

    private void declineDuel() {
        out.room("🚫 " + pendB + " رفض تحدي " + pendA);
        pendA = null;
        pendB = null;
    }

    private void startDuel() {
        duelA = pendA;
        duelB = pendB;
        pendA = null;
        pendB = null;
        int x, y, op = rnd.nextInt(3);
        String q;
        if (op == 0) { x = 3 + rnd.nextInt(10); y = 3 + rnd.nextInt(10); q = x + " × " + y; duelAnswer = String.valueOf(x * y); }
        else if (op == 1) { x = 10 + rnd.nextInt(90); y = 10 + rnd.nextInt(90); q = x + " + " + y; duelAnswer = String.valueOf(x + y); }
        else { x = 50 + rnd.nextInt(50); y = 10 + rnd.nextInt(40); q = x + " − " + y; duelAnswer = String.valueOf(x - y); }
        duelOn = true;
        final long id = ++duelId;
        out.room("⚔️ بدأ التحدي بين " + duelA + " و" + duelB + "!\nأول من يكتب الناتج يفوز: كم ناتج " + q + " ؟");
        worker.schedule(new Runnable() {
            @Override public void run() {
                if (duelOn && duelId == id) {
                    out.room("⌛ انتهى التحدي بدون فائز، الناتج: " + duelAnswer);
                    duelOn = false;
                }
            }
        }, 30, TimeUnit.SECONDS);
    }

    private boolean checkDuel(String from, String t) {
        boolean a = from.equalsIgnoreCase(duelA), b = from.equalsIgnoreCase(duelB);
        if (!a && !b) return false;
        String n = t.trim();
        for (char c = '٠'; c <= '٩'; c++) n = n.replace(c, (char) ('0' + (c - '٠')));
        if (!n.equals(duelAnswer)) return false;
        duelOn = false;
        add(from, 3);
        out.room("🏆 " + from + " فاز على " + (a ? duelB : duelA) + "! +3 نقاط (المجموع " + get(from) + ")");
        return true;
    }

    // ---- special welcome for listed members ----

    private static final String DEFAULT_SPECIAL = "✦━━━━🌟━━━━✦|أهلاً وسهلاً بالنجم {name} 🌹|"
            + "🏅 رتبتك في الغرفة: {role}|⭐ نقاطك: {points} — الترتيب: {rank}|✦━━━━🌟━━━━✦";

    /** Sends the special welcome if this member is on the list. Returns true if it did. */
    boolean specialWelcome(String name, String role, String avatar) {
        remember(name);
        String key = norm(name);
        for (String line : cfg.special.split("\n")) {
            String l = line.trim();
            if (l.isEmpty()) continue;
            int i = l.indexOf('=');
            String who = norm(i < 0 ? l : l.substring(0, i)).replaceFirst("^@", "");
            if (!who.equals(key)) continue;
            String tpl = i < 0 || l.substring(i + 1).trim().isEmpty() ? DEFAULT_SPECIAL : l.substring(i + 1).trim();
            if (cfg.specialPhoto && avatar != null && avatar.startsWith("http")) out.image(avatar);
            out.room(tpl.replace("|", "\n").replace("{name}", name).replace("{role}", roleName(role))
                    .replace("{points}", String.valueOf(get(name))).replace("{rank}", rankText(name)));
            return true;
        }
        return false;
    }

    private static String roleName(String role) {
        String r = role == null ? "" : role.trim().toLowerCase(Locale.ROOT);
        switch (r) {
            case "owner": case "creator": return "المالك";
            case "admin": return "مشرف";
            case "mod": case "moderator": return "مراقب";
            case "member": return "عضو";
            case "none": case "": return "زائر";
            case "outcast": return "محظور";
            default: return role;
        }
    }

    private String rankText(String name) {
        int pts = get(name), rank = 1, players = 0;
        for (int v : points.values()) {
            if (v > 0) players++;
            if (v > pts) rank++;
        }
        return pts > 0 ? rank + " من " + players : "لا ترتيب بعد";
    }

    // ---- member card ----

    private String cardText(String name) {
        int pts = get(name), rank = 1, players = 0;
        for (int v : points.values()) {
            if (v > 0) players++;
            if (v > pts) rank++;
        }
        String line = "✦━━━━🪪━━━━✦";
        return line + "\n" + name + "\n⭐ النقاط: " + pts + "\n🏅 الترتيب: "
                + (pts > 0 ? rank + " من " + players : "لا نقاط بعد") + "\n" + line;
    }

    // ---- points ----

    private int get(String name) {
        Integer v = points.get(name.toLowerCase(Locale.ROOT));
        return v == null ? 0 : v;
    }

    private void add(String name, int p) {
        points.put(name.toLowerCase(Locale.ROOT), get(name) + p);
        if (store != null) {
            StringBuilder sb = new StringBuilder();
            for (Map.Entry<String, Integer> e : points.entrySet())
                sb.append(e.getKey()).append('\t').append(e.getValue()).append('\n');
            store.save(sb.toString());
        }
    }

    private String top() {
        List<Map.Entry<String, Integer>> list = new ArrayList<>(points.entrySet());
        Collections.sort(list, new Comparator<Map.Entry<String, Integer>>() {
            @Override public int compare(Map.Entry<String, Integer> a, Map.Entry<String, Integer> b) {
                return b.getValue() - a.getValue();
            }
        });
        if (list.isEmpty()) return "🏆 لا توجد نقاط بعد، جرّبوا مسابقة أو خمن";
        StringBuilder sb = new StringBuilder("🏆 أفضل الأعضاء: ");
        for (int i = 0; i < Math.min(5, list.size()); i++)
            sb.append(i == 0 ? "" : " | ").append(i + 1).append(") ")
              .append(list.get(i).getKey()).append(" (").append(list.get(i).getValue()).append(")");
        return sb.toString();
    }

    // ---- helpers ----

    private boolean cool(String key, long ms) {
        long now = System.currentTimeMillis();
        Long last = cooldown.get(key);
        if (last != null && now - last < ms) return false;
        cooldown.put(key, now);
        return true;
    }

    private String pick(String[] a) { return a[rnd.nextInt(a.length)]; }

    private static boolean isAdmin(String role) {
        String r = role == null ? "" : role.toLowerCase(Locale.ROOT);
        return r.contains("admin") || r.contains("owner") || r.contains("creator");
    }

    static String norm(String s) {
        return s.toLowerCase(Locale.ROOT).replaceAll("[\\u064B-\\u065F\\u0670\\u0640]", "")
                .replace('أ', 'ا').replace('إ', 'ا').replace('آ', 'ا').replace('ة', 'ه')
                .replace('ى', 'ي').replaceAll("\\s+", " ").trim();
    }

    private static String stripAl(String s) { return s.startsWith("ال") && s.length() > 2 ? s.substring(2) : s; }

    private static String libyaTime() {
        SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US);
        f.setTimeZone(TimeZone.getTimeZone("Africa/Tripoli"));
        return "🕐 الوقت في ليبيا: " + f.format(new Date());
    }

    // ---- calculator: + - * / ( ) and decimals ----

    static String calc(String expr) {
        String s = expr.replace(" ", "").replace('×', '*').replace('÷', '/').replace('،', '.');
        for (char c = '٠'; c <= '٩'; c++) s = s.replace(c, (char) ('0' + (c - '٠')));
        if (s.isEmpty() || s.length() > 60) return "اكتب مسألة مثل: احسب 2+3*4";
        try {
            int[] p = {0};
            double v = sum(s, p);
            if (p[0] != s.length() || Double.isNaN(v) || Double.isInfinite(v)) throw new IllegalArgumentException();
            return "🧮 = " + new BigDecimal(v).round(new MathContext(10)).stripTrailingZeros().toPlainString();
        } catch (RuntimeException e) {
            return "المسألة غير صحيحة، مثال: احسب (2+3)*4";
        }
    }

    private static double sum(String s, int[] p) {
        double v = prod(s, p);
        while (p[0] < s.length() && (s.charAt(p[0]) == '+' || s.charAt(p[0]) == '-')) {
            char op = s.charAt(p[0]++);
            double r = prod(s, p);
            v = op == '+' ? v + r : v - r;
        }
        return v;
    }

    private static double prod(String s, int[] p) {
        double v = unary(s, p);
        while (p[0] < s.length() && (s.charAt(p[0]) == '*' || s.charAt(p[0]) == '/')) {
            char op = s.charAt(p[0]++);
            double r = unary(s, p);
            v = op == '*' ? v * r : v / r;
        }
        return v;
    }

    private static double unary(String s, int[] p) {
        if (p[0] >= s.length()) throw new IllegalArgumentException();
        char c = s.charAt(p[0]);
        if (c == '-') { p[0]++; return -unary(s, p); }
        if (c == '(') {
            p[0]++;
            double v = sum(s, p);
            if (p[0] >= s.length() || s.charAt(p[0]++) != ')') throw new IllegalArgumentException();
            return v;
        }
        int st = p[0];
        while (p[0] < s.length() && (Character.isDigit(s.charAt(p[0])) || s.charAt(p[0]) == '.')) p[0]++;
        return Double.parseDouble(s.substring(st, p[0]));
    }
}
