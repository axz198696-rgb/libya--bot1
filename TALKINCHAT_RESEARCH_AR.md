# نتائج تحليل Talkinchat 6.1.5 المعتمدة في BOT-LIBYA

هذا الملف يوثق فقط ما ظهر في كود التطبيق الذي حلله المستخدم. لا تعتبر أي مرحلة غير موثقة ناجحة.

## 1. طلب المصادقة HTTP

- Endpoint: `https://chatp.net/api?auth_new`
- Content-Type: `application/octet-stream`
- جسم الطلب: Protobuf من نوع `zv` واسمه في `toString()` هو `AuthRequest`.
- استجابة HTTP الناجحة تُحلل كـ Protobuf من نوع `bw` واسمه `AuthResult`.

### AuthRequest: الحقول المؤكدة

| رقم الحقل | الاسم | القيمة التي شوهدت في العميل |
|---:|---|---|
| 1 | type | `login` أو `register` |
| 2 | username | اسم المستخدم بعد trim |
| 3 | password | كلمة المرور بعد trim |
| 4 | captcha_code | قيمة حالة التحقق |
| 5 | captcha_url | قيمة رابط التحقق |
| 6 | sid | `o13.U().toString()` |
| 7 | sdk | `yy4.c().c` |
| 8 | os | `android-test` |
| 9 | ver | `515` |
| 10 | client_ver | `2` |
| 11 | device_id | `yy4.b()` |
| 12 | device_model | `e33.q()` |
| 13 | language | لغة النظام |
| 14 | method | `1` أو `2` من حالة واجهة الدخول |

مصدر الربط: `im.a()` ينشئ `zv`، و`yv` يقرأ 14 حقل String بالترتيب أعلاه، و`il1` يمرر type وusername وpassword وcaptcha وmethod.

**مهم:** القيم الفعلية التي تنتجها `o13.U()` و`yy4.c()` و`yy4.b()` و`e33.q()` لم تُفك بعد. لذلك يطلب الكود الجديد تمريرها صراحةً عبر `ClientMetadata` ولا يخترعها أو يرسل طلباً ناقصاً.

## 2. AuthResult: الاستجابة المؤكدة

| رقم الحقل | الاسم |
|---:|---|
| 1 | result |
| 2 | user_id |
| 3 | photo_url |
| 4 | photo_version |
| 5 | id (يحفظه العميل باسم captcha_id) |
| 6 | message |
| 7 | server |
| 8 | method |
| 9 | enablePing |
| 10 | enableRoomAck |

العميل الأصلي يتحقق من أن `result == "ok"`. وبعدها يحفظ بيانات المستخدم والخادم والصورة والطريقة، ويطلق حدث `login_success` أو `login_migrate_db`.

لا يظهر في كائن AuthResult الذي فُحص حقل access token صريح. لا ينبغي اختراع token أو اعتباره موجوداً.

## 3. مسار أحداث الدخول

1. `us3.g()` يحدد type كـ login/register وmethod كـ 1/2.
2. `il1` يجمع الحقول وينادي `im.a(...)`.
3. `im.a()` يرسل الطلب إلى `auth_new` ويقرأ `bw`.
4. عند النجاح، `il1` يحفظ البيانات ويصدر `login_success` أو `login_migrate_db`.
5. `gm` يسجل `gd(LoginActivity, 7)`.
6. جدول `gd.e()` يثبت أن الرقم 7 يصل إلى فرع LoginActivity.
7. حدث `login_success` يفتح MainActivity ويغلق LoginActivity.
8. حدث `login_migrate_db` يشغل Coroutine اسمها `c9`؛ تفاصيل الترحيل لم تُفحص بعد.

## 4. ما أثبته MainActivity

- يفحص `f25.d()`؛ إذا لم يكن المستخدم مسجلاً، يعيده إلى LoginActivity.
- يشغل `gm(MainActivity, 13)`.
- يسجل مستمعاً عبر `b().a(...)`.
- يفعّل `im.j = true`.
- إذا كانت `im.d` صحيحة، ينادي `im.S(0, "public_rooms")` ويغيّر حالة `jw3.D`.
- عند `from_login=true` يستدعي `oc7.a()`.

لم يظهر جسم `im.S()` أو معنى `im.d` أو `im.j` في المواد التي فُحصت؛ لذلك لا نصنف `im.S()` كاتصال أو مصادقة أو طلب شبكة حتى نفحص تنفيذها.

## 5. واجهة pf

الواجهة التي أُرسلت تحتوي:
- `a(): long`
- `b(int, String)`
- `c(wb2)`
- `close()`
- `d(int, Long)`

والـ invoke المرسل يستدعي `d(0, long)` و`d(1, long)`. هذا يثبت وضع قيمتين رقميتين في حقلين مرقمين فقط. لا يحدد نوع البروتوكول أو وجهة البيانات من دون الكلاس الذي يطبق `pf`.

## 6. مراحل لا تزال غير مثبتة

- استخراج القيم الحقيقية لـ sid وsdk وdevice_id وdevice_model.
- جسم `im.S()` ومسار بدء اتصال MainActivity.
- المصادقة على اتصال WebSocket أو أي socket مستمر.
- بروتوكول دخول الغرفة وACK قبول الانضمام.
- صيغة الرسائل والأحداث التي يرسلها الخادم ويستقبلها.

اختبار TLS أو HTTP أو WebSocket handshake وحده لا يثبت تسجيل الدخول أو دخول غرفة. ولا ينبغي تفعيل الترحيب التلقائي أو إرسال الرسائل قبل إثبات دخول الغرفة واستلام أحداثها.

## 7. ملاحظات تنفيذ BOT-LIBYA

- `TalkinchatAuthApi` يرسل فقط طلب Protobuf مكتمل الحقول إلى auth_new.
- `TalkinchatSession` يحتفظ ببيانات الاستجابة غير السرية، ولا يدّعي أنه اعتماد اتصال WebSocket.
- لا تُخزن كلمة المرور داخل سجل الجلسة.
- لا تُرسل بيانات دخول حقيقية في سجلات التطبيق أو تقارير الاختبار.
