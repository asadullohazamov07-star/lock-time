package com.locktime.security.core;

import java.util.HashMap;
import java.util.Map;

public final class LangManager {
    public static final String LANG_UZ = "uz";
    public static final String LANG_RU = "ru";
    public static final String LANG_EN = "en";

    private static final Map<String, String[]> STRINGS = new HashMap<>();

    static {
        // Format: {uz, ru, en}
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

        put("sec_formula", "Parol formulasi", "Формула пароля", "Password Formula");
        put("formula_hhmm24", "24 soatlik (HH:MM → 1542)", "24-часовой (ЧЧ:ММ → 1542)", "24-Hour (HH:MM → 1542)");
        put("formula_hhmm12", "12 soatlik (hh:MM → 0342)", "12-часовой (чч:ММ → 0342)", "12-Hour (hh:MM → 0342)");
        put("formula_mmhh", "Teskari vaqt (MM:HH → 4215)", "Обратное время (ММ:ЧЧ → 4215)", "Reversed Time (MM:HH → 4215)");
        put("formula_pin_time", "Maxfiy PIN + Vaqt (PIN1542)", "Секретный PIN + Время (PIN1542)", "Secret PIN + Time (PIN1542)");
        put("formula_time_pin", "Vaqt + Maxfiy PIN (1542PIN)", "Время + Секретный PIN (1542PIN)", "Time + Secret PIN (1542PIN)");
        put("formula_hour_pin_min", "Soat + PIN + Daqiqa", "Час + PIN + Минута", "Hour + PIN + Minute");

        put("offset_label", "Vaqt siljishi (Offset): %s daqiqa", "Сдвиг времени (Offset): %s мин", "Time Offset: %s min");
        put("secret_pin_label", "Maxfiy qo'shimcha PIN (2–4 raqam)", "Секретный доп. PIN (2–4 цифры)", "Secret Extra PIN (2–4 digits)");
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
        put("perm_autostart", "Fon / Avto-ishga tushirish (TECNO)", "Автозапуск в фоне (TECNO)", "Background Auto-Start (TECNO)");
        put("perm_system_lock", "Telefon tizim qulfini 'Yo'q / Surish' qilish", "Системная блокировка → Нет / Проведение", "System Lock → None / Swipe");
        put("standalone_badge", "100% Avtonom • Internet, USB va kompyutersiz ishlaydi", "100% Автономно • Работает без ПК, USB и интернета", "100% Standalone • Works without PC, USB or Internet");
        put("granted", "YOQILGAN", "ВКЛЮЧЕНО", "GRANTED");
        put("missing", "YOQISH →", "ВКЛЮЧИТЬ →", "GRANT →");
        put("open_settings", "SOZLASH →", "ОТКРЫТЬ →", "OPEN →");

        put("sec_theme", "Qulf ekrani dizayni va sozlamalar", "Оформление экрана блокировки", "Lock Screen Theme & Options");
        put("opt_seconds", "Qulf ekranida soniyalarni ko'rsatish", "Показывать секунды на экране блокировки", "Show seconds on lock screen");
        put("opt_vibrate", "Tugma bosilganda tebranish", "Вибрация при нажатии", "Vibrate on key press");
        put("opt_boot", "Telefon yonganda avtomatik ishga tushirish", "Автозапуск при включении телефона", "Auto-start on device boot");
        put("opt_app_lock", "Ilova sozlamalarini parol bilan himoyalash", "Защитить настройки паролем", "Protect app settings with PIN");

        put("sec_logs", "Xavfsizlik jurnali (So'nggi urinishlar)", "Журнал безопасности", "Security Activity Log");
        put("logs_empty", "Hozircha urinishlar qayd etilmagan.", "Событий пока нет.", "No security events recorded yet.");
        put("clear_logs", "Tozalash", "Очистить", "Clear");

        // Lock screen UI
        put("lock_enter_pin", "Parolni kiriting", "Введите пароль", "Enter Passcode");
        put("lock_enter_master", "Master PIN kiriting", "Введите Мастер-PIN", "Enter Master PIN");
        put("lock_wrong_pin", "Parol noto'g'ri!", "Неверный пароль!", "Incorrect Passcode!");
        put("lock_cooldown", "Ko'p xato! %d soniya kuting", "Слишком много попыток! Ждите %dс", "Too many attempts! Wait %ds");
        put("lock_master_btn", "Master PIN", "Мастер-PIN", "Master PIN");
        put("lock_time_btn", "Vaqt paroli", "Пароль времени", "Time PIN");
        put("lock_delete", "O'chirish", "Удалить", "Delete");
        put("lock_app_gate", "Sozlamalarga kirish uchun joriy vaqt parolini yoki Master PIN ni kiriting", "Введите текущий пароль времени или Мастер-PIN для доступа к настройкам", "Enter current Time PIN or Master PIN to access settings");

        // Notifications & messages
        put("notif_title", "Lock Time himoyasi faol", "Защита Lock Time активна", "Lock Time Protection Active");
        put("notif_body", "Ekran qulfi real vaqtda ishlayapti", "Блокировка экрана работает в реальном времени", "Real-time dynamic screen lock is running");
        put("need_overlay_msg", "Avval 'Ilovalar ustidan ko'rsatish' ruxsatini bering!", "Сначала разрешите показ поверх других окон!", "Please grant 'Display over other apps' permission first!");
        put("need_master_msg", "Xavfsizlik uchun avval Master PIN o'rnating!", "Для безопасности сначала задайте Мастер-PIN!", "Please set a Backup Master PIN first for safety!");
        put("saved_ok", "Sozlamalar saqlandi", "Настройки сохранены", "Settings saved");
        put("master_saved_ok", "Master PIN muvaffaqiyatli saqlandi!", "Мастер-PIN успешно сохранён!", "Master PIN saved successfully!");
        put("pin_invalid_len", "PIN kamida 2 raqam bo'lishi kerak", "PIN должен содержать минимум 2 цифры", "PIN must be at least 2 digits");
        put("master_invalid_len", "Master PIN 4 dan 8 tagacha raqam bo'lishi kerak", "Мастер-PIN должен быть от 4 до 8 цифр", "Master PIN must be 4 to 8 digits");

        // Log types
        put("log_unlock_time", "Vaqt paroli bilan ochildi", "Разблокировано паролем времени", "Unlocked with Time PIN");
        put("log_unlock_master", "Master PIN bilan ochildi", "Разблокировано Мастер-PIN", "Unlocked with Master PIN");
        put("log_wrong_pin", "Noto'g'ri parol urinishi", "Неудачная попытка входа", "Wrong passcode attempt");
        put("log_locked", "Ekran qulflandi", "Экран заблокирован", "Screen locked");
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
