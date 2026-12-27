"""The admin page in Russian. The keys are the English texts, so a missing translation shows English."""

RUSSIAN = {
    "Admin": "Администратор",
    "Password": "Пароль",
    "Sign in": "Войти",
    "Sign out": "Выйти",
    "The password is wrong.": "Неверный пароль.",
    "Too many tries. Wait {wait}.": "Слишком много попыток. Подождите {wait}.",
    "Set FINORA_ADMIN_PASSWORD in the server's settings. It is unrelated to any Finora account.": (
        "Он задан в настройках сервера как FINORA_ADMIN_PASSWORD и не связан ни с одним аккаунтом Finora."
    ),
    "Overview": "Обзор",
    "Users": "Пользователи",
    "Storage": "Хранилище",
    "Space": "Место",
    "Claude today": "Claude сегодня",
    "{count} active": "активных: {count}",
    "{count} waiting": "ждут: {count}",
    "Records saved {ago}": "Записи сохранены {ago}",
    "Not saved yet": "Ещё не сохранено",
    "Can't be reached": "Недоступно",
    "Another server has taken over": "Хранилище занял другой сервер",
    "This server has stopped: another one was started with the same storage. Switch this one off.": (
        "Этот сервер остановился: с тем же хранилищем запущен другой. Этот можно выключить."
    ),
    "The storage can't be reached. The server goes on and will save its records as soon as it can.": (
        "Хранилище недоступно. Сервер работает дальше и сохранит записи, как только сможет."
    ),
    "Folder": "Папка",
    "On the server": "На сервере",
    "copies of all users": "копии всех пользователей",
    "Claude, 30 days": "Claude, 30 дней",
    "suggestions": "предложений",
    "Waiting for approval": "Ждут одобрения",
    "Approve": "Одобрить",
    "Decline": "Отклонить",
    "signed up {ago}": "регистрация {ago}",
    "Nobody uses the server yet. Register in the app, then approve the account here.": (
        "Сервером пока никто не пользуется. Зарегистрируйтесь в приложении и одобрите аккаунт здесь."
    ),
    "seen {ago}": "был на связи {ago}",
    "never seen": "ещё не заходил",
    "blocked": "заблокирован",
    "waiting": "ждёт одобрения",
    "active": "активен",
    "{used} of {limit}": "{used} из {limit}",
    "Claude's requests, last 30 days": "Запросы Claude за 30 дней",
    "Claude's requests by day": "Запросы Claude по дням",
    "Day": "День",
    "Requests": "Запросы",
    "Suggestions": "Предложения",
    "As a table": "Таблицей",
    "No requests in this time.": "За это время запросов не было.",
    "Server": "Сервер",
    "Version": "Версия",
    "Running": "Работает",
    "since {time}": "с {time}",
    "Updates": "Обновления",
    "checked {ago}": "проверено {ago}",
    "Up to date": "Актуальная версия",
    "Updated {ago}": "Обновлён {ago}",
    "The last update didn't start and was taken back": "Последнее обновление не запустилось, вернулась прежняя версия",
    "The last check failed": "Последняя проверка не удалась",
    "Not set up": "Не настроены",
    "No check for {ago}: look at finora-update.timer": "Давно не проверялось ({ago}): посмотрите на finora-update.timer",
    "Telegram bot": "Telegram-бот",
    "Off": "Выключен",
    "Telegram doesn't answer yet": "Telegram пока не отвечает",
    "AI assistants": "ИИ-ассистенты",
    "On": "Включены",
    "New accounts": "Новые аккаунты",
    "Open, you approve each one": "Открыты, каждый одобряете вы",
    "Closed": "Закрыты",
    "You can't see anybody's money here. It is encrypted on their phones with keys this server doesn't have.": (
        "Чужих денег здесь не видно: они зашифрованы на телефонах ключами, которых у сервера нет."
    ),
    "Devices": "Устройства",
    "signed in {ago}": "вход {ago}",
    "Disconnect": "Отключить",
    "No device is signed in.": "Ни на одном устройстве нет входа.",
    "Backups": "Резервные копии",
    "Copy for AI assistants": "Копия для ИИ",
    "Keys for AI assistants": "Ключи для ИИ",
    "Friends": "Друзья",
    "none": "нет",
    "the last one {ago}": "последняя {ago}",
    "Block": "Заблокировать",
    "Unblock": "Разблокировать",
    "A blocked user can't sign in, and Claude can't use their keys. Nothing is deleted.": (
        "Заблокированный не может войти, а его ключи для Claude не работают. Ничего не удаляется."
    ),
    "Delete the account": "Удалить аккаунт",
    "All copies on the server are deleted for good. What is on the phone stays. Write {login} to confirm.": (
        "Все копии на сервере удаляются навсегда. Данные на телефоне остаются. Для подтверждения напишите {login}."
    ),
    "The login doesn't match, nothing was deleted.": "Логин не совпал, ничего не удалено.",
    "Delete for good": "Удалить навсегда",
    "The page is too old. Try again.": "Страница устарела. Попробуйте ещё раз.",
    "Not Found": "Такой страницы нет",
    "just now": "только что",
    "{count} min ago": "{count} мин назад",
    "{count} h ago": "{count} ч назад",
    "{count} days ago": "{count} дн. назад",
    "{count} s": "{count} с",
    "{count} min": "{count} мин",
    "Language": "Язык",
}


def say(language: str, text: str, **values: object) -> str:
    return (RUSSIAN.get(text, text) if language == "ru" else text).format(**values)
