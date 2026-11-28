# Z-Post — انشر مرة واحدة… في كل مكان

تطبيق Android ينشر الفيديو الواحد على إنستغرام ويوتيوب وتيك توك وX وفيسبوك وثريدز، مع خادم صغير على Firebase يتولى النشر.

```
android/            تطبيق Android (Kotlin + Jetpack Compose، واجهة عربية)
functions/          الخادم: Cloud Functions (TypeScript) — الربط مع المنصات والنشر
firestore.rules     صلاحيات قاعدة البيانات
storage.rules       صلاحيات تخزين الفيديو
.github/workflows/  بناء APK ونشر الخادم تلقائياً
```

## التشغيل لأول مرة

كل الخطوات تتم من المتصفح، ولا تحتاج إلى حاسوب مثبّت عليه أدوات تطوير.

### 1. GitHub
1. أنشئ مستودعاً خاصاً باسم `z-post` وارفع محتوى هذا المجلد كما هو.
2. الأسرار تُضاف من: Settings ← Secrets and variables ← Actions ← New repository secret.

### 2. Firebase
1. من [console.firebase.google.com](https://console.firebase.google.com) أنشئ مشروعاً (مثلاً `z-post-tactico`) وفعّل خطة **Blaze** (الدفع حسب الاستخدام، ضرورية لـ Cloud Functions؛ الاستخدام الشخصي يبقى ضمن الحصة المجانية غالباً).
2. Authentication ← Sign-in method ← فعّل **Email/Password**.
3. Firestore Database ← Create database ← الموقع `eur3 (europe-west)`.
4. Storage ← Get started (نفس المنطقة).
5. Project settings ← Your apps ← Android ← اسم الحزمة `com.zied.zpost` ← نزّل `google-services.json` وانسخ محتواه كاملاً في سرّ GitHub باسم `GOOGLE_SERVICES_JSON`.
6. Project settings ← Service accounts ← Generate new private key ← انسخ محتوى الملف في سرّ باسم `FIREBASE_SERVICE_ACCOUNT`، ثم من [IAM](https://console.cloud.google.com/iam-admin/iam) امنح حساب الخدمة هذا دور **Owner** (للمشروع الشخصي فقط، واحتفظ بالمفتاح سراً).
7. أضف سرّاً باسم `FIREBASE_PROJECT_ID` قيمته معرّف المشروع.

### 3. عنوان الرجوع (Redirect URI)
سجّل هذا العنوان نفسه في كل منصة:

```
https://europe-west1-<FIREBASE_PROJECT_ID>.cloudfunctions.net/authCallback
```

### 4. تطبيقات المطوّرين (أضف كل مفتاح كسرّ في GitHub بالاسم المكتوب)

| المنصة | أين | ماذا تفعل | الأسرار |
| --- | --- | --- | --- |
| إنستغرام | [developers.facebook.com](https://developers.facebook.com/apps) | أنشئ تطبيق Business ← أضف حالة الاستخدام «Instagram API with Instagram login» ← أضف عنوان الرجوع ← Roles: أضف حسابك كـ Instagram Tester واقبل الدعوة من إعدادات إنستغرام | `IG_APP_ID` `IG_APP_SECRET` |
| فيسبوك | نفس تطبيق Meta | أضف «Facebook Login for Business» وعنوان الرجوع في Valid OAuth Redirect URIs | `FB_APP_ID` `FB_APP_SECRET` (من App settings ← Basic) |
| ثريدز | نفس تطبيق Meta | أضف حالة الاستخدام «Access the Threads API» ← عنوان الرجوع ← أضف حسابك كـ Threads Tester | `THREADS_APP_ID` `THREADS_APP_SECRET` |
| يوتيوب | [console.cloud.google.com](https://console.cloud.google.com) (نفس مشروع Firebase) | فعّل YouTube Data API v3 وYouTube Analytics API ← OAuth consent screen: External، ثم **Publish app** (في وضع Testing تنتهي صلاحية الربط كل 7 أيام) ← Credentials ← OAuth client ID ← Web application ← عنوان الرجوع | `GOOGLE_CLIENT_ID` `GOOGLE_CLIENT_SECRET` |
| تيك توك | [developers.tiktok.com](https://developers.tiktok.com) | أنشئ تطبيقاً ← أضف Login Kit وContent Posting API ← عنوان الرجوع ← النطاقات user.info.basic, video.upload, video.publish, video.list ← استخدم Sandbox وأضف حسابك كـ Target user | `TIKTOK_CLIENT_KEY` `TIKTOK_CLIENT_SECRET` |
| X | [developer.x.com](https://developer.x.com) | أنشئ تطبيقاً ← User authentication settings: OAuth 2.0، النوع Web App، الصلاحية Read and write ← عنوان الرجوع ← اشترِ رصيداً صغيراً وحدّد سقف إنفاق | `X_CLIENT_ID` `X_CLIENT_SECRET` |

لا يلزم إعداد كل المنصات دفعة واحدة: المنصة التي لم تُعدّ بعد تبقى بلا ربط.

### 5. النشر والتثبيت
1. Actions ← **Deploy backend** ← Run workflow (يرفع الخادم وينسخ المفاتيح إلى Firebase).
2. Actions ← **Build APK** ← Run workflow ← نزّل `Z-Post-apk` من نتيجة التشغيل وثبّته على الهاتف.
3. افتح التطبيق ← أنشئ حساباً ← الحسابات ← اربط كل منصة.

عند تعديل أي مفتاح لاحقاً: حدّث السرّ في GitHub ثم أعد تشغيل **Deploy backend**.

## الموافقات الرسمية (ابدأها مبكراً)
- **تيك توك:** قبل المراجعة يصل الفيديو كمسودة في صندوق تطبيق تيك توك. بعد اعتماد Content Posting API غيّر `TIKTOK_MODE` إلى `direct` في ملف `functions/.env` وأعد تشغيل Deploy backend.
- **يوتيوب:** قبل اجتياز تدقيق YouTube API Services تُرفع الفيديوهات خاصة. قدّم نموذج التدقيق من صفحة YouTube API Services.
- **Meta:** في وضع التطوير يعمل التطبيق لحساباتك (أصحاب الأدوار) دون مراجعة. المراجعة مطلوبة فقط عند فتحه لمستخدمين آخرين.

## قبل النشر على Google Play
- أنشئ مفتاح توقيع خاصاً بدل `android/app/debug.keystore`.
- انشر سياسة خصوصية، واطلب مراجعات Meta وGoogle وتيك توك لكل الصلاحيات.
- الواجهة مكتوبة بالعربية مباشرة في الكود؛ انقلها إلى `strings.xml` لدعم الإنجليزية والفرنسية.
