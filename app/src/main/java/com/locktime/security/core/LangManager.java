package com.locktime.security.core;

import java.util.HashMap;
import java.util.Map;

public final class LangManager {
    public static final String LANG_UZ = "uz";
    public static final String LANG_RU = "ru";
    public static final String LANG_EN = "en";

    private static final Map<String, String[]> STRINGS = new HashMap<>();

    static {
        put("app_title", "Lock Time", "Lock Time", "Lock Time");
        put("subtitle_realtime", "Real-vaqt dinamik ekran qulfi", "Динамическая блокировка в реальном времени", "Real-Time Dynamic Screen Lock");
        put("status_active", "HIMOYA FAOL", "ЗАЩИТА АКТИВНА", "PROTECTION ACTIVE");
        put("status_inactive", "O'CHIRILGAN", "ВЫКЛЮЧЕНО", "DISABLED");
        put("toggle_enable", "Lock Time qulfini yoqish", "Включить Lock Time", "Enable Lock Time");
        put("toggle_enable_desc", "Ekran o'chganda avtomatik qulflaydi va vaqtga qarab parolni o'zgartiradi", "Автоблокировка при выключении экрана со сменой пароля по времени", "Auto-locks on screen off with live clock-based password");
        put("live_password", "Joriy real-vaqt parol", "Текущий пароль", "Current Live Password");
        put("next_change_in", "Keyingi parol o'zgarishiga: %ds", "До смены пароля: %dс", "Next password change in: %ds");
        put("test_lock_btn", "Qulfni sinab ko'rish", "Проверить экран блокировки", "Test Lock Screen");
        put("lock_now_btn", "Ekranni hozir qulflash", "Заблокировать сейчас", "Lock Screen Now");

        // Tabs
        put("tab_lock", "Qulf", "Замок", "Lock");
        put("tab_shield", "Antivirus", "Антивирус", "Antivirus");
        put("tab_apps", "Ilovalar", "Приложения", "Apps");

        // Formulas
        put("sec_formula", "Parol formulasi", "Формула пароля", "Password Formula");
        put("formula_hhmm24", "24 soatlik (HH:MM → 1542)", "24-часовой (ЧЧ:ММ → 1542)", "24-Hour (HH:MM → 1542)");
        put("formula_hhmm12", "12 soatlik (hh:MM → 0342)", "12-часовой (чч:ММ → 0342)", "12-Hour (hh:MM → 0342)");
        put("formula_mmhh", "Teskari vaqt (MM:HH → 4215)", "Обратное время (ММ:ЧЧ → 4215)", "Reversed Time (MM:HH → 4215)");
        put("formula_pin_time", "Maxfiy PIN + Vaqt (PIN1542)", "Секретный PIN + Время (PIN1542)", "Secret PIN + Time (PIN1542)");
        put("formula_time_pin", "Vaqt + Maxfiy PIN (1542PIN)", "Время + Секретный PIN (1542PIN)", "Time + Secret PIN (1542PIN)");
        put("formula_hour_pin_min", "Soat + PIN + Daqiqa", "Час + PIN + Минута", "Hour + PIN + Minute");
        put("formula_shift_24", "Raqam siljishi (+N Caesar: 1542 → 4875)", "Сдвиг цифр (+N Цезарь: 1542 → 4875)", "Digit Shift (+N Caesar: 1542 → 4875)");
        put("formula_date_time", "Kun + Soat + Daqiqa (DDHHMM)", "День + Час + Минута (ДДЧЧММ)", "Day + Hour + Minute (DDHHMM)");

        put("offset_label", "Vaqt siljishi (Offset): %s daqiqa", "Сдвиг времени (Offset): %s мин", "Time Offset: %s min");
        put("shift_label", "Raqam siljishi (+N): +%d", "Сдвиг цифр (+N): +%d", "Digit Shift (+N): +%d");
        put("secret_pin_label", "Maxfiy qo'shimcha PIN (2–4 raqam, AES shifrlangan)", "Секретный доп. PIN (2–4 цифры, AES)", "Secret Extra PIN (2–4 digits, AES encrypted)");
        put("secret_pin_hint", "Masalan: 77", "Например: 77", "Example: 77");
        put("save_btn", "Saqlash", "Сохранить", "Save");

        put("sec_master", "Zaxira Master PIN (Favqulodda kirish)", "Резервный Мастер-PIN", "Backup Master PIN");
        put("master_set", "Master PIN o'rnatilgan (xavfsiz SHA-256)", "Мастер-PIN установлен (SHA-256)", "Master PIN set (SHA-256 secured)");
        put("master_not_set", "Master PIN o'rnatilmagan! O'rnatish tavsiya etiladi", "Мастер-PIN не задан! Рекомендуется установить", "Master PIN not set! Recommended");
        put("set_master_btn", "Master PIN o'rnatish / o'zgartirish", "Задать / изменить Мастер-PIN", "Set / Change Master PIN");
        put("master_hint", "4–8 raqamli zaxira parol", "Резервный пароль (4–8 цифр)", "4–8 digit recovery PIN");
        put("master_confirm_hint", "Master PIN ni qayta kiriting", "Повторите Мастер-PIN", "Confirm Master PIN");
        put("master_mismatch", "Master PIN lar mos kelmadi!", "Мастер-PIN не совпадают!", "Master PINs do not match!");

        put("sec_permissions", "Tizim ruxsatlari (Mukammal ishlash uchun)", "Системные разрешения", "System Permissions");
        put("perm_overlay", "Ilovalar ustidan ko'rsatish (Majburiy)", "Поверх других окон (Обязательно)", "Display over other apps (Required)");
        put("perm_notif", "Bildirishnomalar ruxsati (Servis uchun)", "Уведомления (Для сервиса)", "Notifications (For foreground service)");
        put("perm_battery", "Batareya cheklovini o'chirish", "Отключить оптимизацию батареи", "Ignore battery optimization");
        put("perm_admin", "Qurilma administratori (Tezkor qulf)", "Администратор устройства", "Device Admin (Instant Lock)");
        put("perm_access", "Mukammal himoya (Accessibility blok)", "Расширенная защита (Accessibility)", "Enhanced Shield (Accessibility)");
        put("perm_camera", "Kamera ruxsati (Intruder Selfie uchun)", "Камера (Для фото нарушителя)", "Camera (For Intruder Selfie)");
        put("perm_autostart", "Fon / Avto-ishga tushirish (TECNO)", "Автозапуск в фоне (TECNO)", "Background Auto-Start (TECNO)");
        put("perm_system_lock", "Telefon tizim qulfini 'Yo'q / Surish' qilish", "Системная блокировка → Нет / Проведение", "System Lock → None / Swipe");
        put("standalone_badge", "100% Avtonom • Internet, USB va kompyutersiz ishlaydi", "100% Автономно • Работает без ПК, USB и интернета", "100% Standalone • Works without PC, USB or Internet");
        put("granted", "YOQILGAN", "ВКЛЮЧЕНО", "GRANTED");
        put("missing", "YOQISH →", "ВКЛЮЧИТЬ →", "GRANT →");
        put("open_settings", "SOZLASH →", "ОТКРЫТЬ →", "OPEN →");

        put("sec_theme", "Kuchaytirilgan Xavfsizlik va Dizayn", "Усиленная безопасность и дизайн", "Advanced Security & Theme");
        put("opt_scramble", "Raqamlarni aralashtirish (Scramble Keypad)", "Перемешивать цифры (Scramble)", "Scramble Keypad Digits");
        put("opt_stealth", "Soatni yashirish (Stealth Mode)", "Скрыть часы (Stealth Mode)", "Hide Clock (Stealth Mode)");
        put("opt_intruder", "Xato terganni yashirin rasmga olish (3+ xatoda)", "Скрытое фото нарушителя (3+ ошибки)", "Intruder Selfie on 3+ failed attempts");
        put("opt_anti_uninstall", "Ruxsatsiz o'chirishdan himoya (Anti-Uninstall)", "Защита от удаления (Anti-Uninstall)", "Anti-Uninstall Settings Guard");
        put("opt_biometric", "Barmoq izi / Face ID zaxira ochish", "Вход по отпечатку / Face ID", "Biometric Unlock Backup");
        put("opt_sensor_mon", "Kamera / Mikrofon jonli kuzatuvi (ovozsiz)", "Мониторинг камеры/микрофона (без звука)", "Live Camera / Mic Monitor (silent)");
        put("opt_seconds", "Qulf ekranida soniyalarni ko'rsatish", "Показывать секунды на экране блокировки", "Show seconds on lock screen");
        put("opt_vibrate", "Tugma bosilganda tebranish", "Вибрация при нажатии", "Vibrate on key press");
        put("opt_boot", "Telefon yonganda avtomatik ishga tushirish", "Автозапуск при включении телефона", "Auto-start on device boot");
        put("opt_app_lock", "Ilova sozlamalarini parol bilan himoyalash", "Защитить настройки паролем", "Protect app settings with PIN");

        // Security Center / Antivirus / Intruder
        put("sec_av_title", "Antivirus va Josuslikka qarshi Skaner", "Антивирус и сканер шпионских угроз", "Antivirus & Spyware Scanner");
        put("av_scan_btn", "To'liq tekshirish (Scan)", "Полная проверка (Scan)", "Run Full Security Scan");
        put("av_scanning", "Ilovalar tekshirilmoqda...", "Сканирование приложений...", "Scanning installed apps...");
        put("av_summary", "Tekshirildi: %d ta ilova • Xavfli: %d • Shubhali: %d", "Проверено: %d • Опасных: %d • Подозрительных: %d", "Scanned: %d apps • High Risk: %d • Suspicious: %d");
        put("av_clean", "Hech qanday xavfli kuzatuvchi ilova topilmadi.", "Опасных шпионских приложений не найдено.", "No high-risk spyware threats detected.");
        put("sec_device_ctrl", "Qurilma nazorati (Admin / Accessibility / Sensorlar)", "Контроль устройства (Админ / Доступность / Сенсоры)", "Device Control (Admins / Accessibility / Sensors)");
        put("sec_intruders", "Buzg'unchilar suratlari (Intruder Selfie)", "Фото нарушителей (Intruder Selfie)", "Intruder Selfies");
        put("intruders_empty", "Hozircha ruxsatsiz urinish suratlari yo'q.", "Снимков нарушителей пока нет.", "No intruder photos captured yet.");
        put("view_btn", "Ko'rish", "Открыть", "View");

        // Apps manager
        put("apps_title", "Qurilma ilovalari va Xavfsizlik boshqaruvi", "Приложения устройства и управление защитой", "Device Apps & Security Control");
        put("apps_search_hint", "Ilova nomi yoki paket bo'yicha qidirish...", "Поиск по названию или пакету...", "Search app name or package...");
        put("filter_all", "Barchasi", "Все", "All");
        put("filter_risky", "Xavfli/Shubhali", "Опасные", "Risky");
        put("filter_locked", "Qulflangan", "Защищённые", "Locked");
        put("risk_danger", "XAVFLI", "ОПАСНО", "HIGH RISK");
        put("risk_warn", "SHUBHALI", "ПОДОЗР.", "SUSPICIOUS");
        put("risk_safe", "XAVFSIZ", "БЕЗОПАСНО", "SAFE");
        put("app_lock_label", "App Lock", "Блокировка", "App Lock");
        put("app_allow_btn", "Ruxsat berish", "Разрешить", "Trust/Allow");
        put("app_trusted_btn", "Ishonchli ✓", "Доверенное ✓", "Trusted ✓");
        put("app_block_btn", "Bloklash", "Блок", "Block");
        put("app_blocked_btn", "Bloklangan ⛔", "Заблокир. ⛔", "Blocked ⛔");
        put("app_prep_uninstall", "O'chirish / Ruxsatlar", "Удалить / Права", "Prep Uninstall");

        put("prep_title", "Ilovani o'chirishga tayyorlash", "Подготовка к удалению", "Prepare App for Uninstall");
        put("prep_desc", "Android xavfsizligi sababli boshqa ilovaning Device Admin yoki Accessibility ruxsatini tizim menyusidan 1 bosishda o'chirish kerak, so'ngra o'chirish oynasi ochiladi:", "Из-за защиты Android сначала отключите Администратор устройства / Спец. возможности или права в настройках, затем удалите:", "Due to Android sandboxing, disable Device Admin / Accessibility / permissions in system settings if active, then trigger uninstall:");
        put("prep_open_admin", "1. Device Admin ro'yxatini ochish", "1. Открыть Администраторы устройства", "1. Open Device Admin Settings");
        put("prep_open_access", "2. Accessibility ro'yxatini ochish", "2. Открыть Спец. возможности", "2. Open Accessibility Settings");
        put("prep_open_perms", "3. Ilova ruxsatlarini ochish", "3. Открыть права приложения", "3. Open App Permissions");
        put("prep_do_uninstall", "4. Ilovani o'chirish (Uninstall)", "4. Удалить приложение", "4. Uninstall App Now");

        put("sec_logs", "Xavfsizlik jurnali (So'nggi hodisalar)", "Журнал безопасности", "Security Activity Log");
        put("logs_empty", "Hozircha hodisalar qayd etilmagan.", "Событий пока нет.", "No security events recorded yet.");
        put("clear_logs", "Tozalash", "Очистить", "Clear");

        // Lock screen UI
        put("lock_enter_pin", "Parolni kiriting", "Введите пароль", "Enter Passcode");
        put("lock_enter_master", "Master PIN kiriting", "Введите Мастер-PIN", "Enter Master PIN");
        put("lock_wrong_pin", "Parol noto'g'ri!", "Неверный пароль!", "Incorrect Passcode!");
        put("lock_cooldown", "Ko'p xato! %d soniya kuting", "Слишком много попыток! Ждите %dс", "Too many attempts! Wait %ds");
        put("lock_master_btn", "Master PIN", "Мастер-PIN", "Master PIN");
        put("lock_time_btn", "Vaqt paroli", "Пароль времени", "Time PIN");
        put("lock_app_gate", "Sozlamalarga kirish uchun joriy vaqt parolini yoki Master PIN ni kiriting", "Введите текущий пароль времени или Мастер-PIN для доступа к настройкам", "Enter current Time PIN or Master PIN to access settings");
        put("lock_app_shield", "Himoyalangan ilova: parolni kiriting", "Защищённое приложение: введите пароль", "Protected App: Enter Passcode");
        put("lock_spy_blocked", "Ushbu ilova Lock Time tomonidan bloklangan!", "Приложение заблокировано Lock Time!", "App is blocked by Lock Time Security!");
        put("bio_prompt_title", "Lock Time Biometrik Kirish", "Биометрический вход Lock Time", "Lock Time Biometric Unlock");
        put("bio_prompt_sub", "Qulfni ochish uchun barmoq izi yoki yuzingizni tasdiqlang", "Подтвердите отпечаток или лицо", "Verify fingerprint or face to unlock");
        put("bio_cancel", "Parol bilan", "По паролю", "Use PIN");

        // Notifications & messages
        put("notif_title", "Lock Time himoyasi faol", "Защита Lock Time активна", "Lock Time Protection Active");
        put("notif_body", "Real-vaqt qulf va qurilma nazorati ishlayapti", "Замок и контроль устройства активны", "Real-time lock & device monitor active");
        put("alert_spy_notif_title", "Shubhali nazorat aniqlandi!", "Обнаружена подозрительная активность!", "Suspicious Device Access Detected!");
        put("alert_cam_used", "Kamera ishga tushdi: %s", "Камера запущена: %s", "Camera activated during: %s");
        put("alert_mic_used", "Mikrofon ishga tushdi: %s", "Микрофон запущен: %s", "Microphone activated during: %s");
        put("need_overlay_msg", "Avval 'Ilovalar ustidan ko'rsatish' ruxsatini bering!", "Сначала разрешите показ поверх других окон!", "Please grant 'Display over other apps' permission first!");
        put("need_master_msg", "Xavfsizlik uchun avval Master PIN o'rnating!", "Для безопасности сначала задайте Мастер-PIN!", "Please set a Backup Master PIN first for safety!");
        put("need_access_msg", "Ilovalarni va Anti-Uninstall ni bloklash uchun 'Mukammal himoya (Accessibility)' ni yoqing!", "Для блокировки приложений включите Accessibility!", "Please enable Accessibility Shield for App Lock & Spyware Blocking!");
        put("saved_ok", "Sozlamalar saqlandi", "Настройки сохранены", "Settings saved");
        put("master_saved_ok", "Master PIN muvaffaqiyatli saqlandi!", "Мастер-PIN успешно сохранён!", "Master PIN saved successfully!");
        put("pin_invalid_len", "PIN kamida 2 raqam bo'lishi kerak", "PIN должен содержать минимум 2 цифры", "PIN must be at least 2 digits");
        put("master_invalid_len", "Master PIN 4 dan 8 tagacha raqam bo'lishi kerak", "Мастер-PIN должен быть от 4 до 8 цифр", "Master PIN must be 4 to 8 digits");

        // Log types
        put("log_unlock_time", "Vaqt paroli bilan ochildi", "Разблокировано паролем времени", "Unlocked with Time PIN");
        put("log_unlock_master", "Master PIN bilan ochildi", "Разблокировано Мастер-PIN", "Unlocked with Master PIN");
        put("log_unlock_bio", "Biometriya bilan ochildi", "Разблокировано биометрией", "Unlocked with Biometrics");
        put("log_wrong_pin", "Noto'g'ri parol urinishi", "Неудачная попытка входа", "Wrong passcode attempt");
        put("log_locked", "Ekran qulflandi", "Экран заблокирован", "Screen locked");
        put("log_intruder_photo", "Buzg'unchi suratga olindi", "Сделано фото нарушителя", "Intruder selfie captured");
        put("log_cam_sensor", "Kamera ishga tushishi qayd etildi", "Зафиксирован запуск камеры", "Camera activation detected");
        put("log_mic_sensor", "Mikrofon ishga tushishi qayd etildi", "Зафиксирован запуск микрофона", "Mic activation detected");
        put("log_spy_blocked", "Shubhali ilova bloklandi", "Подозрительное приложение заблокировано", "Blocked suspicious app");
        put("log_anti_uninstall", "O'chirish / Sozlama urinishi to'sildi", "Попытка удаления заблокирована", "Blocked uninstall/settings tamper");
    }

    private static void put(String key, String uz, String ru, String en) {
        STRINGS.put(key, new String[]{uz, ru, en});
    }

    public static String get(String lang, String key) {
        String[] arr = STRINGS.get(key);
        if (arr == null) return key;
        if (LANG_RU.equals(lang)) return arr[1];
        if (LANG_EN.equals(lang)) return arr[2];
        return arr[0];
    }

    public static String format(String lang, String key, Object... args) {
        return String.format(get(lang, key), args);
    }
}
