تشغيل البوت على خادم (VPS) - Ubuntu 22.04 أو 24.04
====================================================

مهم: شغّل البوت في مكان واحد فقط. أوقفه في الهاتف قبل تشغيله على الخادم، وإلا سيتقاتل الاتصالان.

1) الاتصال بالخادم
   من الهاتف استخدم تطبيق Termius أو أي تطبيق SSH، ومن الكمبيوتر: ssh root@عنوان_الخادم

2) تثبيت جافا وإنشاء مستخدم للبوت (نفّذ الأوامر بالترتيب)
   sudo apt update
   sudo apt install -y openjdk-17-jre-headless
   sudo useradd -r -m -d /opt/libya-bot -s /usr/sbin/nologin botlibya

3) رفع الملفات إلى /opt/libya-bot
   ارفع هذه الملفات الثلاثة (من Termius ثم SFTP، أو بالأمر scp):
   bot-vps.jar  و  bot.properties.example  و  libya-bot.service

4) ضبط الإعدادات
   cd /opt/libya-bot
   sudo cp bot.properties.example bot.properties
   sudo nano bot.properties          # اكتب اسم الحساب وكلمة المرور واسم الغرفة
   sudo chown -R botlibya:botlibya /opt/libya-bot
   sudo chmod 600 /opt/libya-bot/bot.properties

5) تشغيله كخدمة تعمل دائماً وتعود بعد إعادة تشغيل الخادم
   sudo cp /opt/libya-bot/libya-bot.service /etc/systemd/system/
   sudo systemctl daemon-reload
   sudo systemctl enable --now libya-bot

6) المتابعة
   sudo systemctl status libya-bot      # حالة الخدمة
   sudo journalctl -u libya-bot -f      # السجل المباشر (Ctrl+C للخروج)
   sudo systemctl restart libya-bot     # بعد تعديل bot.properties
   sudo systemctl stop libya-bot        # إيقاف

ملاحظات
- بطاقة الترحيب المصوّرة غير متاحة على الخادم، ويُرسل بدلها ترحيب نصي.
- النقاط والمنشورات وقوائم VIP تُحفظ في state.properties، فلا تحذفه.
- إذا ظهر "رفض الخادم الدخول" فتحقق من اسم الحساب وكلمة المرور، ثم أعد التشغيل.
- لا تشارك ملف bot.properties مع أحد، ففيه كلمة المرور.
