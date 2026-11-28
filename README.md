# Z-Post — انشر مرة واحدة… في كل مكان

تطبيق Android ينشر الفيديو الواحد على إنستغرام ويوتيوب وتيك توك وX وفيسبوك **مباشرة من الهاتف**، بلا خادم وبلا اشتراكات.

```
android/            التطبيق (Kotlin + Jetpack Compose، واجهة عربية)
docs/callback.html  صفحة الرجوع بعد تسجيل الدخول (GitHub Pages)
functions/          نسخة الخادم على Firebase — اختيارية، لوقت النشر على Google Play
.github/workflows/  بناء ملف APK تلقائياً
```

## كيف يعمل
1. تضع مفاتيح المطوّر لكل منصة في شاشة **الإعدادات** داخل التطبيق. تبقى على الهاتف فقط، ولا تُرفع إلى GitHub.
2. تربط حساباتك من شاشة **الحسابات**. بعد تسجيل الدخول تعيدك صفحة `callback.html` إلى التطبيق.
3. تختار الفيديو والوصف، فيرفعه الهاتف إلى كل منصة واحدة بعد الأخرى، حتى لو أغلقت التطبيق.

## التشغيل لأول مرة

### 1. تفعيل صفحة الرجوع (مرة واحدة)
في المستودع: **Settings ← Pages**، ثم في Branch اختر `main` والمجلد `/docs`، واضغط **Save**. بعد دقيقة تعمل الصفحة على:

```
https://ziedazzabi.github.io/Z-Post/callback.html
```

هذا هو **عنوان الرجوع (Redirect URI)** الذي تسجّله في كل منصة. يجب أن يبقى المستودع **عاماً** لأن GitHub Pages المجانية تعمل على المستودعات العامة فقط، ولا يوجد في المستودع أي سرّ.

### 2. تثبيت التطبيق
**Actions ← Build APK ←** آخر تشغيل ناجح ← نزّل `Z-Post-apk` وثبّته.

### 3. تطبيقات المطوّرين (مجانية، وانسخ مفاتيحها إلى شاشة الإعدادات)

| المنصة | أين | ماذا تفعل |
| --- | --- | --- |
| إنستغرام | [developers.facebook.com/apps](https://developers.facebook.com/apps) | أنشئ تطبيقاً من نوع Business، وأضف حالة الاستخدام «Instagram API with Instagram login»، وسجّل عنوان الرجوع، ثم أضف حسابك في Roles كـ Instagram Tester واقبل الدعوة من إعدادات إنستغرام. المفاتيح: Instagram App ID وApp Secret |
| فيسبوك | نفس تطبيق Meta | أضف «Facebook Login for Business» وسجّل عنوان الرجوع في Valid OAuth Redirect URIs. المفاتيح: App ID وApp Secret من App settings ← Basic |
| يوتيوب | [console.cloud.google.com](https://console.cloud.google.com) | أنشئ مشروعاً وفعّل YouTube Data API v3. في OAuth consent screen اختر External ثم **Publish app** (في وضع Testing ينتهي الربط كل 7 أيام). أنشئ OAuth client ID من نوع **Web application** مع عنوان الرجوع |
| تيك توك | [developers.tiktok.com](https://developers.tiktok.com) | أنشئ تطبيقاً وأضف Login Kit وContent Posting API، وسجّل عنوان الرجوع، ثم استخدم Sandbox وأضف حسابك كـ Target user |
| X | [developer.x.com](https://developer.x.com) | في User authentication settings اختر OAuth 2.0، والنوع Web App، والصلاحية Read and write، وسجّل عنوان الرجوع. اشترِ رصيداً صغيراً وضع سقف إنفاق |

لا يلزم إعداد كل المنصات دفعة واحدة.

## الموافقات الرسمية (ابدأها مبكراً)
- **تيك توك:** قبل المراجعة يصل الفيديو كمسودة في صندوق تطبيق تيك توك. بعد اعتماد Content Posting API فعّل «نشر علني مباشر» في الإعدادات.
- **يوتيوب:** قبل اجتياز تدقيق YouTube API Services تُرفع الفيديوهات خاصة.
- **Meta:** في وضع التطوير يعمل التطبيق لحساباتك (أصحاب الأدوار) دون مراجعة.

## قبل النشر على Google Play
وجود مفاتيح المنصات داخل التطبيق مقبول للاستخدام الشخصي فقط. للنشر العام انتقل إلى نسخة الخادم في `functions/` (تحتاج Firebase بخطة Blaze)، وأنشئ مفتاح توقيع خاصاً بدل `android/app/debug.keystore`.
