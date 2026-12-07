# همراه تک1 (HamrahTek1) — دستیار برنامه‌ریزی هوشمند آفلاین

**همراه تک1** یک اپلیکیشن بومی اندروید (Kotlin + Jetpack Compose + Material 3) با رابط کاربری کاملاً راست‌به‌چپ (RTL)، تم تیره با رنگ‌های تاکیدی بنفش و صورتی، و تقویم جلالی است که به‌صورت **۱۰۰٪ آفلاین** کار می‌کند و تمام داده‌های کاربر را به‌طور محلی روی دستگاه ذخیره می‌نماید.

## ویژگی‌های کلیدی

- **معرفی اولیه (Onboarding) ۴ صفحه‌ای**: صفحات معرفی با تصاویر برداری اختصاصی، نشانگرهای مرحله و پیمایش نرم.
- **امروز (Today)**: نوار تقویم جلالی هفتگی، راهنمای قدم‌به‌قدم (Coach Marks)، خلاصه پیشرفت روزانه، فعالیت‌های روز، پیگیری سریع عادت‌ها و روتین‌ها.
- **مدیریت هدف‌ها (Goals)**: تب‌های «فعال» و «شروع نشده»، جستجو، آرشیو، فرم ساخت و ویرایش هدف با تقویم جلالی و محاسبه خودکار پیشرفت از فعالیت‌های متصل.
- **عادت‌ساز (Habits)**: ثبت تیک روزانه، محاسبه زنجیره فعلی (Current Streak) و بهترین زنجیره (Best Streak)، نمایش تاریخچه ۷ روزه و ویرایش/آرشیو.
- **فعالیت‌ها و کارها (Activities)**: فیلتر وضعیت و اولویت، زمان‌بندی ساعتی، اتصال به هدف‌ها، دسته‌بندی رنگی و یادآور محلی.
- **روتین‌های شخصی (Routines)**: ساخت روتین با گام‌های متعدد، ساعت اجرا و ثبت تکمیل روزانه.
- **گزارش عملکرد (Statistics)**: نمودار ۷ روزه با `Compose Canvas`، تفکیک روزانه/هفتگی/ماهانه و تحلیل بر اساس دسته‌بندی.
- **دستیار هوشمند آفلاین (Offline Assistant)**: پردازشگر مبتنی بر قوانین محلی فارسی (بدون نیاز به اینترنت یا سرور) برای ساخت خودکار هدف، کار، عادت، تقسیم هدف به مراحل کوچک و پیشنهاد برنامه روزانه.
- **یادآوری‌های محلی (WorkManager)**: زمان‌بندی اعلان‌های یادآور برای کارها، عادت‌ها، هدف‌ها و خلاصه روزانه.
- **شخصی‌سازی کامل**: انتخاب تم تاکیدی، مدیریت دسته‌بندی‌های دلخواه، تنظیم ارقام فارسی/انگلیسی، پروفایل محلی و پاک‌سازی اطلاعات.

## معماری و فناوری‌ها

- **زبان و رابط کاربری**: Kotlin, Jetpack Compose, Material Design 3, `Vazirmatn` Bundled Font
- **معماری**: MVVM + Repository Pattern
- **پایگاه‌داده محلی**: Room (`AppDatabase` شامل ۹ موجودیت)
- **تنظیمات کاربر**: Jetpack DataStore Preferences
- **زمان‌بندی اعلان**: WorkManager + NotificationManager
- **مسیریابی**: Jetpack Navigation Compose (همراه با مدیریت BackStack و BackHandler)
- **تقویم جلالی**: مبدل و انتخاب‌گر بومی جلالی (`JalaliCalendar.kt`)

## ساختار پروژه

```
app/src/main/java/com/example/
├── MainActivity.kt
├── PlanYarApplication.kt
├── components/        # کامپوننت‌های مشترک، نوار پایین، منوی کشویی، انتخاب‌گر جلالی
├── data/
│   ├── local/         # Room Entities, DAOs, AppDatabase
│   ├── preferences/   # DataStore Preferences
│   └── repository/    # PlannerRepository
├── domain/            # مدل‌ها و موتور دستیار آفلاین (OfflineAssistantEngine)
├── features/          # صفحات (onboarding, today, goals, habits, activities, routines, stats, assistant, drawer)
├── navigation/        # مسیرها و گراف ناوبری
├── notifications/     # NotificationHelper, ReminderWorker, ReminderScheduler
├── presentation/      # PlannerViewModel و PlannerUiState
├── ui/theme/          # Color, Type, Theme (RTL + Accent Themes)
└── utilities/         # JalaliCalendar, PersianTextUtils
```

## دستورات ساخت و تست (Gradle)

> تمام دستورات از ریشه پروژه اجرا می‌شوند:

- **ساخت نسخه دیباگ (APK)**:
  ```bash
  gradle :app:assembleDebug
  ```
  خروجی APK در مسیر `app/build/outputs/apk/debug/app-debug.apk` ایجاد می‌شود.

- **اجرای تست‌های واحد و Robolectric**:
  ```bash
  gradle :app:testDebugUnitTest
  ```
