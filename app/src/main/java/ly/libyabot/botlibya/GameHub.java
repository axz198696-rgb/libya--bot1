package ly.libyabot.botlibya;

import java.util.*;
import java.util.concurrent.*;

/**
 * Isolated room-game engine. It never reads or writes the Talkinchat socket/protocol.
 * All game rewards are delegated to BotBrain's existing points store.
 */
final class GameHub {
    interface Out { void room(String text); void dm(String user, String text); }
    interface Points { int get(String user); void change(String user, int amount); }

    private final Out out;
    private final Points points;
    private final ScheduledExecutorService worker;
    private final Random random = new Random();
    private final LinkedHashMap<String,String> players = new LinkedHashMap<>();
    private final HashMap<String,String> teams = new HashMap<>();
    private final HashMap<String,String> roles = new HashMap<>();
    private final HashMap<String,String> votes = new HashMap<>();
    private String mode = "";
    private String host = "";
    private String answer = "";
    private String leader = "";
    private String item = "";
    private int secret;
    private int redScore, blueScore, highestBid;
    private long roundId;
    private boolean started;

    private static final String[][] QUIZ = {
        {"ما عاصمة ليبيا؟","طرابلس","طرابلس"},
        {"كم عدد أضلاع المثلث؟","3","ثلاثة"},
        {"ما الكوكب المعروف بالكوكب الأحمر؟","المريخ","المريخ"},
        {"ما ناتج 9 × 8؟","72","اثنان وسبعون"},
        {"ما أكبر محيط في العالم؟","الهادي","المحيط الهادي"},
        {"ما عاصمة تونس؟","تونس","تونس"},
        {"كم دقيقة في الساعة؟","60","ستون"},
        {"ما الحيوان الذي يُلقب بسفينة الصحراء؟","الجمل","جمل"},
        {"ما الغاز الذي تتنفسه النباتات من الهواء؟","ثاني اكسيد الكربون","co2"},
        {"كم عدد أيام السنة الكبيسة؟","366","ثلاثمئة وستة وستون"}
    };
    private static final String[][] TREASURES = {
        {"شيء له أسنان ولا يعض، ما هو؟","المشط"},
        {"كلما أخذت منه كبر، ما هو؟","الحفرة"},
        {"يمشي بلا قدمين ويبكي بلا عينين، ما هو؟","السحاب"},
        {"له أوراق وليس نباتاً وله جلد وليس حيواناً، ما هو؟","الكتاب"},
        {"ما الشيء الذي يكتب ولا يقرأ؟","القلم"}
    };
    private static final String[][] CASES = {
        {"اختفت الجائزة من غرفة مغلقة. وُجدت آثار ماء قرب النافذة، وكان الجو ممطراً. من أين دخل السارق؟","النافذة"},
        {"رجل وجد آثار أقدام في الثلج تنتهي عند شجرة ولا تعود. كيف اختفى؟","تسلق الشجرة"},
        {"انطفأ الضوء لدقيقة، وبعدها اختفت ساعة من الطاولة. ما أول شيء يجب فحصه؟","الباب"}
    };

    GameHub(Out out, Points points, ScheduledExecutorService worker) {
        this.out = out; this.points = points; this.worker = worker;
    }

    boolean onText(String from, String raw) {
        String text = raw == null ? "" : raw.trim();
        if (text.isEmpty()) return false;
        String n = norm(text);
        if (n.equals("العاب") || n.equals("الالعاب") || n.equals("games") || n.equals("!games")) {
            out.room(help()); return true;
        }
        if (startCommand(n, from)) return true;
        if (mode.isEmpty()) return false;

        if (n.equals("انضم") || n.equals("انضم مافيا") || n.equals("انضم ناجين")
                || n.equals("انضم الخائن") || n.equals("انضم للعب")) {
            return join(from);
        }
        if (mode.equals("war") || mode.equals("castle")) return teamAction(from, n);
        if (mode.equals("sniper")) return sniperAction(from, n);
        if (mode.equals("mafia") || mode.equals("traitor")) return socialAction(from, n);
        if (mode.equals("duel")) return duelAction(from, n);
        if (mode.equals("survivors")) return survivorAction(from, n);
        if (mode.equals("treasure")) return answerAction(from, n, "🎁 عثر " + from + " على الكنز!");
        if (mode.equals("quiz")) return answerAction(from, n, "🧠 إجابة صحيحة من " + from + "!");
        if (mode.equals("detective")) return answerAction(from, n, "🕵️ حلّ " + from + " القضية!");
        if (mode.equals("king")) return answerAction(from, n, "👑 " + from + " أصبح ملك الغرفة!");
        if (mode.equals("auction")) return auctionAction(from, n);
        return false;
    }

    private boolean startCommand(String n, String from) {
        if (n.equals("حرب") || n.equals("حرب القبائل") || n.equals("ابدأ حرب القبائل")) {
            begin("war", from, "⚔️ بدأت حرب القبائل! اكتب «فريق احمر» أو «فريق ازرق» للانضمام، ثم هجوم أو دفاع. لإنهائها: انهاء الحرب."); return true;
        }
        if (n.equals("قناص") || n.equals("القناص") || n.equals("ابدأ القناص")) {
            begin("sniper", from, "🎯 تحدي القناص بدأ! الرقم السري بين 1 و10. اكتب: طلق 5 (بدّل الرقم)."); secret=1+random.nextInt(10); scheduleTimeout(60,"انتهى وقت القناص دون إصابة الهدف."); return true;
        }
        if (n.equals("مافيا")) {
            begin("mafia", from, "🕶️ لعبة المافيا: يحتاج اللعب 4 أعضاء على الأقل. اكتب «انضم مافيا»، ثم «ابدأ المافيا»."); return true;
        }
        if (n.equals("ابدأ المافيا")) {
            if (mode.equals("mafia")) return startSocial("mafia");
            begin("mafia", from, "🕶️ لعبة المافيا: اكتب «انضم مافيا» لجمع اللاعبين، ثم «ابدأ المافيا»."); return true;
        }
        if (n.startsWith("مبارزة ") || n.startsWith("تحدي مبارزة ")) {
            begin("duel", from, "🥊 بدأت المبارزة بين " + from + " و" + textTarget(n) + ". اكتب «قبول المبارزة» للبدء.");
            String target=textTarget(n); if (!target.isEmpty()) players.put(key(target),target);
            players.put(key(from),from); return true;
        }
        if (n.equals("مبارزة") || n.equals("ابدأ المبارزة")) {
            begin("duel", from, "🥊 تحدي المبارزة جاهز! اكتب «انضم» للاعب الثاني، ثم «ابدأ الجولة»."); players.put(key(from),from); return true;
        }
        if (n.equals("اخر الناجين") || n.equals("آخر الناجين") || n.equals("ابدأ الناجين")) {
            begin("survivors", from, "🏝️ آخر الناجين! اكتب «انضم ناجين» ثم «ابدأ الجولة»؛ كل لاعب يحاول النجاة."); return true;
        }
        if (n.equals("كنز") || n.equals("البحث عن الكنز") || n.equals("ابدأ الكنز")) {
            String[] q=pick(TREASURES);
            begin("treasure", from, "🗺️ بدأ البحث عن الكنز! " + q[0] + " (أول إجابة صحيحة تفوز).");
            answer=q[1]; scheduleTimeout(60,"انتهى وقت البحث عن الكنز. الإجابة كانت: "+answer); return true;
        }
        if (n.equals("مزاد") || n.equals("المزاد")) {
            begin("auction", from, "🔨 بدأ المزاد! اكتب «زايد 10» للمزايدة بالنقاط. لإنهاء المزاد: انهاء المزاد.");
            item=pick(new String[]{"درع ذهبي","تاج الغرفة","كنز نادر","وسام البطل","سيف أسطوري"}); out.room("🎁 المعروض: "+item+" — أعلى مزايدة تبدأ من نقطة واحدة."); scheduleTimeout(90,"انتهى وقت المزاد."); return true;
        }
        if (n.equals("ملك الغرفة") || n.equals("ابدأ ملك الغرفة")) {
            begin("king", from, "👑 تحدي ملك الغرفة! أول من يحل السؤال يفوز باللقب والنقاط.");
            askQuiz(); scheduleTimeout(60,"انتهى التحدي دون فائز. الإجابة: "+answer); return true;
        }
        if (n.equals("تحدي المعلومات") || n.equals("معلومات") || n.equals("ابدأ المعلومات")) {
            begin("quiz", from, "📚 بدأ تحدي المعلومات! أول إجابة صحيحة تفوز."); askQuiz(); scheduleTimeout(60,"انتهى التحدي دون فائز. الإجابة: "+answer); return true;
        }
        if (n.equals("المحقق السري") || n.equals("تحقيق") || n.equals("ابدأ التحقيق")) {
            begin("detective", from, "🕵️ قضية جديدة: " + pickCase()[0] + " — اكتب «حل القضية» ثم الحل."); scheduleTimeout(90,"أُغلقت القضية دون حل. الإجابة: "+answer); return true;
        }
        if (n.equals("اقتحام القلعة") || n.equals("القلعة") || n.equals("ابدأ القلعة")) {
            begin("castle", from, "🏰 بدأ اقتحام القلعة! اختاروا «فريق احمر» للمهاجمين أو «فريق ازرق» للمدافعين. هجوم/تحصين ثم انهاء القلعة."); return true;
        }
        if (n.equals("الخائن")) {
            begin("traitor", from, "🗡️ لعبة الخائن: انضموا بكتابة «انضم الخائن»، ثم «ابدأ الخائن» لتوزيع الأدوار السرية."); return true;
        }
        if (n.equals("ابدأ الخائن")) {
            if (mode.equals("traitor")) return startSocial("traitor");
            begin("traitor", from, "🗡️ لعبة الخائن: انضموا بكتابة «انضم الخائن»، ثم «ابدأ الخائن»."); return true;
        }
        if (n.equals("ابدأ الجولة") && mode.equals("survivors")) return startSurvivors();
        if (n.equals("ابدأ الجولة") && mode.equals("duel")) return startDuel();
        if (n.equals("انهاء الحرب") && mode.equals("war")) return finishTeams("war");
        if ((n.equals("انهاء القلعة") || n.equals("انهاء الاقتحام")) && mode.equals("castle")) return finishTeams("castle");
        if (n.equals("انهاء المزاد") && mode.equals("auction")) return finishAuction();
        return false;
    }

    private void begin(String next, String by, String message) {
        cancelTimer(); mode=next; host=by; players.clear(); teams.clear(); roles.clear(); votes.clear();
        leader=""; highestBid=0; redScore=0; blueScore=0; started=false; answer="";
        roundId++; out.room(message);
    }
    private boolean join(String from) {
        if (started) { out.room("الجولة بدأت بالفعل، انتظر الجولة التالية."); return true; }
        players.put(key(from),from); out.room("✅ انضم " + from + " للعبة. عدد اللاعبين: " + players.size()); return true;
    }

    private boolean teamAction(String from, String n) {
        if (n.startsWith("فريق احمر") || n.startsWith("فريق أحمر")) {
            players.put(key(from),from); teams.put(key(from),"red"); out.room("🔴 انضم " + from + " للفريق الأحمر."); return true;
        }
        if (n.startsWith("فريق ازرق") || n.startsWith("فريق أزرق")) {
            players.put(key(from),from); teams.put(key(from),"blue"); out.room("🔵 انضم " + from + " للفريق الأزرق."); return true;
        }
        if (mode.equals("war") && n.equals("هجوم") || mode.equals("castle") && n.equals("هجوم")) {
            if (!teams.containsKey(key(from))) { out.room("اختار فريقك أولاً: فريق احمر أو فريق ازرق."); return true; }
            if ("red".equals(teams.get(key(from)))) redScore += 2; else blueScore += 2;
            out.room("⚔️ سجّل " + from + " هجوماً لفريقه. النقاط: 🔴 " + redScore + " | 🔵 " + blueScore); return true;
        }
        if (n.equals("دفاع") || n.equals("تحصين")) {
            if (!teams.containsKey(key(from))) { out.room("اختار فريقك أولاً: فريق احمر أو فريق ازرق."); return true; }
            if ("red".equals(teams.get(key(from)))) redScore++; else blueScore++;
            out.room("🛡️ تم تسجيل الدفاع. 🔴 " + redScore + " | 🔵 " + blueScore); return true;
        }
        if ((n.equals("انهاء الحرب") && mode.equals("war")) || ((n.equals("انهاء القلعة") || n.equals("انهاء الاقتحام")) && mode.equals("castle")))
            return finishTeams(mode);
        return false;
    }
    private boolean finishTeams(String type) {
        if (redScore==blueScore) out.room("🤝 انتهت الجولة بالتعادل! 🔴 "+redScore+" — 🔵 "+blueScore);
        else {
            String team=redScore>blueScore?"red":"blue"; String label=team.equals("red")?"الفريق الأحمر":"الفريق الأزرق";
            for (String k:teams.keySet()) if (team.equals(teams.get(k))) points.change(players.get(k),5);
            out.room("🏆 فاز "+label+"! 🔴 "+redScore+" — 🔵 "+blueScore+" — لكل فائز +5 نقاط.");
        }
        reset(); return true;
    }

    private boolean sniperAction(String from, String n) {
        if (n.startsWith("طلق ") || n.startsWith("تصويب ")) {
            String value=n.substring(n.indexOf(' ')+1).trim();
            try {
                int guess=Integer.parseInt(value);
                if (guess==secret) { points.change(from,6); out.room("🎯 إصابة مباشرة! "+from+" هو القناص المحترف. +6 نقاط."); reset(); }
                else out.room(guess<secret?"⬆️ الهدف أعلى. حاول مرة ثانية.":"⬇️ الهدف أقل. حاول مرة ثانية.");
            } catch(NumberFormatException e) { out.room("اكتب: طلق 7 (رقم من 1 إلى 10)."); }
            return true;
        }
        return false;
    }

    private boolean startSocial(String type) {
        if (players.size()<4) { out.room("نحتاج 4 لاعبين على الأقل قبل بدء اللعبة. اكتبوا «انضم "+(type.equals("mafia")?"مافيا":"الخائن")+"»."); return true; }
        List<String> names=new ArrayList<>(players.keySet()); Collections.shuffle(names,random);
        String hidden=names.get(0);
        for (String k:names) {
            String role=k.equals(hidden)?(type.equals("mafia")?"مافيا":"الخائن"):"مواطن";
            roles.put(k,role); out.dm(players.get(k),"🎭 دورك السري في لعبة "+(type.equals("mafia")?"المافيا":"الخائن")+": "+role);
        }
        started=true; votes.clear();
        out.room("🎭 بدأت اللعبة! تم إرسال الأدوار في الخاص. ناقشوا ثم اكتبوا «تصويت اسم_العضو». لا تصوّتوا خارج اللاعبين.");
        scheduleTimeout(180,"انتهى وقت التصويت ولم تُحسم الجولة."); return true;
    }
    private boolean socialAction(String from, String n) {
        if (n.equals("ابدأ المافيا") && mode.equals("mafia")) return startSocial("mafia");
        if (n.equals("ابدأ الخائن") && mode.equals("traitor")) return startSocial("traitor");
        if (n.startsWith("تصويت ")) {
            if (!started || !players.containsKey(key(from))) { out.room("يجب أن تكون لاعباً في الجولة لتصوّت."); return true; }
            String target=n.substring(6).trim().replaceFirst("^@","");
            if (!players.containsKey(key(target))) { out.room("هذا العضو ليس لاعباً في الجولة."); return true; }
            votes.put(key(from),key(target));
            if (votes.size()>=players.size()) resolveSocial();
            else out.room("🗳️ تم تسجيل صوت "+from+" ("+votes.size()+"/"+players.size()+").");
            return true;
        }
        return false;
    }
    private void resolveSocial() {
        HashMap<String,Integer> count=new HashMap<>();
        for (String v:votes.values()) count.put(v,count.containsKey(v)?count.get(v)+1:1);
        String eliminated=""; int max=0;
        for (Map.Entry<String,Integer> e:count.entrySet()) if (e.getValue()>max) {max=e.getValue(); eliminated=e.getKey();}
        String hidden="";
        for (Map.Entry<String,String> e:roles.entrySet()) if (!"مواطن".equals(e.getValue())) hidden=e.getKey();
        boolean won=eliminated.equals(hidden);
        out.room("🗳️ تم إخراج "+players.get(eliminated)+". "+(won?"🎉 فاز المواطنون واكتشفوا الخائن!":"🕶️ نجا صاحب الدور السري وفاز!"));
        for (String k:players.keySet()) if (won && "مواطن".equals(roles.get(k)) || !won && k.equals(hidden)) points.change(players.get(k),5);
        reset();
    }

    private boolean duelAction(String from, String n) {
        if (n.equals("قبول المبارزة")) { players.put(key(from),from); return startDuel(); }
        if (n.equals("ابدأ الجولة")) return startDuel();
        if (n.matches("\\d+")) {
            if (!started || !players.containsKey(key(from))) return false;
            if (n.equals(answer)) { points.change(from,7); out.room("🥊 فاز "+from+" بالمبارزة! +7 نقاط."); reset(); }
            return true;
        }
        return false;
    }
    private boolean startDuel() {
        if (players.size()<2) { out.room("نحتاج لاعبين اثنين للمبارزة."); return true; }
        int a=4+random.nextInt(9), b=4+random.nextInt(9); answer=String.valueOf(a*b); started=true;
        out.room("🥊 سؤال المبارزة: كم ناتج "+a+" × "+b+"؟ أول لاعب من المتنافسين يجيب يفوز.");
        scheduleTimeout(45,"انتهت المبارزة دون فائز."); return true;
    }

    private boolean startSurvivors() {
        if (players.size()<2) { out.room("نحتاج لاعبين اثنين على الأقل."); return true; }
        started=true; List<String> outNames=new ArrayList<>();
        for (String k:new ArrayList<>(players.keySet())) if (random.nextInt(100)<35) { outNames.add(players.get(k)); players.remove(k); }
        out.room("🌪️ انتهت موجة الخطر! خرج: "+(outNames.isEmpty()?"لا أحد":joinNames(outNames))+". المتبقون: "+players.size());
        if (players.size()==1) { String k=players.keySet().iterator().next(); points.change(players.get(k),10); out.room("🏆 "+players.get(k)+" هو آخر الناجين! +10 نقاط."); reset(); }
        else if (players.isEmpty()) { out.room("لم ينجُ أحد هذه الجولة."); reset(); }
        else out.room("اكتبوا «نجاة» للمشاركة في الموجة التالية.");
        return true;
    }
    private boolean survivorAction(String from, String n) {
        if (n.equals("ابدأ الجولة")) return startSurvivors();
        if (n.equals("نجاة")) {
            if (!started || !players.containsKey(key(from))) return false;
            if (random.nextInt(100)<40) { players.remove(key(from)); out.room("💥 خرج "+from+" من المنافسة! المتبقون: "+players.size()); }
            else out.room("🛡️ نجا "+from+" من الخطر!");
            if (players.size()==1) { String k=players.keySet().iterator().next(); points.change(players.get(k),10); out.room("🏆 "+players.get(k)+" آخر الناجين! +10 نقاط."); reset(); }
            else if (players.isEmpty()) reset();
            return true;
        }
        return false;
    }

    private boolean answerAction(String from, String n, String winText) {
        String guess=n;
        if (mode.equals("detective") && n.startsWith("حل القضية")) guess=n.substring("حل القضية".length()).trim();
        if (mode.equals("king") && n.startsWith("اجابة ")) guess=n.substring(6).trim();
        if (norm(guess).equals(norm(answer))) {
            points.change(from,mode.equals("king")?8:6);
            out.room(winText+" +"+(mode.equals("king")?8:6)+" نقاط.");
            reset(); return true;
        }
        if (mode.equals("detective") && n.startsWith("حل القضية")) { out.room("❌ ليس هذا الحل. راجع الأدلة وحاول مرة أخرى."); return true; }
        return false;
    }

    private boolean auctionAction(String from, String n) {
        if (!n.startsWith("زايد ")) return false;
        try {
            int bid=Integer.parseInt(n.substring(5).trim());
            if (bid<=highestBid || bid<=0) { out.room("يجب أن تكون المزايدة أعلى من "+highestBid+"."); return true; }
            if (points.get(from)<bid) { out.room("رصيدك لا يكفي لهذه المزايدة. رصيدك: "+points.get(from)); return true; }
            highestBid=bid; leader=from; out.room("🔨 "+from+" زايد "+bid+" نقطة على "+item+". أعلى مزايدة الآن: "+highestBid+"."); return true;
        } catch(NumberFormatException e) { out.room("اكتب: زايد 15"); return true; }
    }
    private boolean finishAuction() {
        if (leader.isEmpty()) out.room("انتهى المزاد دون مزايدات.");
        else {
            if (points.get(leader)<highestBid) out.room("أُلغي المزاد لأن رصيد الفائز لم يعد كافياً.");
            else { points.change(leader,-highestBid); points.change(leader,3); out.room("🏆 فاز "+leader+" بـ"+item+" مقابل "+highestBid+" نقطة، وحصل على +3 نقاط مكافأة."); }
        }
        reset(); return true;
    }

    private void askQuiz() { String[] q=pick(QUIZ); answer=q[1]; out.room("❓ "+q[0]); }
    private String[] pickCase() { String[] q=pick(CASES); answer=q[1]; return q; }
    private String[] pick(String[][] values) { return values[random.nextInt(values.length)]; }
    private String pick(String[] values) { return values[random.nextInt(values.length)]; }

    private void scheduleTimeout(int seconds, final String message) {
        final long id=++roundId;
        worker.schedule(new Runnable(){@Override public void run(){if(!mode.isEmpty() && roundId==id){out.room("⌛ "+message); if(mode.equals("auction")) finishAuction(); else reset();}}},seconds,TimeUnit.SECONDS);
    }
    private void cancelTimer() { roundId++; }
    private void reset() { cancelTimer(); mode=""; host=""; players.clear(); teams.clear(); roles.clear(); votes.clear(); leader=""; started=false; answer=""; }
    private static String textTarget(String n) { int i=n.indexOf(' '); return i<0?"":n.substring(i+1).replaceFirst("^@","").trim(); }
    private static String key(String s) { return norm(s).toLowerCase(Locale.ROOT); }
    private static String norm(String s) { return s.toLowerCase(Locale.ROOT).replaceAll("[\\u064B-\\u065F\\u0670\\u0640]","").replace('أ','ا').replace('إ','ا').replace('آ','ا').replace('ة','ه').replace('ى','ي').replaceAll("\\s+"," ").trim(); }
    private static String joinNames(List<String> names) { StringBuilder b=new StringBuilder(); for(String s:names){if(b.length()>0)b.append("، ");b.append(s);}return b.toString(); }
    private String help() {
        return "🎮 ألعاب BOT-LIBYA (لعبة واحدة في الغرفة كل مرة):\n"
          +"⚔️ حرب القبائل: حرب القبائل ← فريق احمر/فريق ازرق ← هجوم/دفاع ← انهاء الحرب\n"
          +"🎯 القناص: القناص ← طلق 5\n"
          +"🕶️ المافيا: مافيا ← انضم مافيا (4+) ← ابدأ المافيا ← تصويت اسم\n"
          +"🥊 المبارزة: مبارزة ← انضم ← ابدأ الجولة\n"
          +"🏝️ آخر الناجين: آخر الناجين ← انضم ناجين ← ابدأ الجولة ← نجاة\n"
          +"🗺️ البحث عن الكنز: البحث عن الكنز (حل اللغز)\n"
          +"🔨 المزاد: المزاد ← زايد 10 ← انهاء المزاد\n"
          +"👑 ملك الغرفة: ملك الغرفة (أجب عن السؤال)\n"
          +"📚 تحدي المعلومات: تحدي المعلومات (أجب عن السؤال)\n"
          +"🕵️ المحقق السري: المحقق السري ← حل القضية [الحل]\n"
          +"🏰 اقتحام القلعة: اقتحام القلعة ← فريق احمر/فريق ازرق ← هجوم/تحصين ← انهاء القلعة\n"
          +"🗡️ الخائن: الخائن ← انضم الخائن (4+) ← ابدأ الخائن ← تصويت اسم\n"
          +"⭐ الجوائز تضاف إلى رصيد النقاط الحالي.";
    }
}
