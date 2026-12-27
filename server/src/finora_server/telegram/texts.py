"""What the bot says. The keys are the English texts."""

from finora_server.languages import Language, Translations, translate

TRANSLATIONS: Translations = {
    "ru": {
        "Hello! I keep track of what friends spend together. Ask the one who made the event for an invitation link.": (
            "Привет! Я помню, кто сколько потратил в общем событии. Попросите того, кто его создал, прислать ссылку-приглашение."
        ),
        "Every event has a pinned message at the top of this chat. Press a button there first.": (
            "У каждого события есть закреплённое сообщение вверху чата. Сначала нажмите кнопку под ним."
        ),
        "This button is too old. Use the newest message, or open the invitation link again.": (
            "Эта кнопка устарела. Нажмите кнопку под последним сообщением или ещё раз откройте ссылку-приглашение."
        ),
        "This invitation doesn't work any more. Ask for a new one.": "Это приглашение больше не работает. Попросите новое.",
        "You are invited to “{event}”. Who are you?": "Вас пригласили в «{event}». Кто вы?",
        "Somebody else": "Меня здесь нет",
        "What is your name? Others in the event will see it.": "Как вас зовут? Имя увидят все участники.",
        "Somebody has this name already. Write another one.": "Такое имя уже есть. Напишите другое.",
        "Welcome, {name}! You are in “{event}” now. Everything you add here, the others see.": (
            "Добро пожаловать, {name}! Теперь вы в «{event}». Всё, что вы добавите, увидят остальные."
        ),
        "You are in “{event}” already, as {name}.": "Вы уже в «{event}», как {name}.",
        "Add a purchase": "Добавить покупку",
        "I paid somebody back": "Вернуть долг",
        "Summary": "Итоги",
        "My balance": "Мой баланс",
        "History": "История",
        "Menu": "Меню",
        "“{event}”": "«{event}»",
        "Spent together": "Потрачено вместе",
        "To be even": "Чтобы рассчитаться",
        "Everybody is even.": "Все в расчёте.",
        "Nothing is spent yet.": "Пока ничего не потрачено.",
        "You paid {paid} and had {had}.": "Вы заплатили {paid}, на вас пришлось {had}.",
        "You get {amount} from {name}": "{name} вернёт вам {amount}",
        "You give {amount} to {name}": "Вы отдаёте {amount} → {name}",
        "You are even with everybody.": "Вы со всеми в расчёте.",
        "{payer} paid {amount}": "{payer}: {amount}",
        "{payer} gave {receiver} {amount}": "{payer} → {receiver}: {amount}",
        "How much did you pay, and for what? Such as: 45.50 pizza": "Сколько вы заплатили и за что? Например: 45.50 пицца",
        "I don't understand the amount. Write it like this: 45.50 pizza": "Не понимаю сумму. Напишите так: 45.50 пицца",
        "This event has no currency {currency}. There are: {known}": "В событии нет валюты {currency}. Есть: {known}",
        "{amount}{note}\nWho shares it? Everybody pays the same.": "{amount}{note}\nНа кого делим? Все платят поровну.",
        "Save": "Сохранить",
        "Cancel": "Отмена",
        "Cancelled.": "Отменено.",
        "Choose at least one person.": "Выберите хотя бы одного человека.",
        "Saved: {amount}{note}": "Записано: {amount}{note}",
        "Whom did you pay back?": "Кому вы вернули?",
        "How much did you give {name}? Such as: 45.50": "Сколько вы отдали? Кому: {name}. Например: 45.50",
        "Saved: you gave {name} {amount}": "Записано: вы отдали {amount} → {name}",
        "Delete my last ones": "Удалить свои записи",
        "Which one is wrong?": "Какая запись лишняя?",
        "You have added nothing yet.": "Вы ещё ничего не добавляли.",
        "Deleted: {what}": "Удалено: {what}",
        "Leave the event": "Выйти из события",
        "You will not see “{event}” any more. What you added stays. Leave?": (
            "Вы больше не увидите «{event}». Ваши записи останутся. Выйти?"
        ),
        "Yes, leave": "Да, выйти",
        "You have left “{event}”.": "Вы вышли из «{event}».",
        "Too fast. Wait a minute.": "Слишком быстро. Подождите минуту.",
        "“{event}” is settled. You can still look at it.": "«{event}»: все рассчитались. Историю можно смотреть и дальше.",
        "Something went wrong. Try again a little later.": "Что-то пошло не так. Попробуйте немного позже.",
    },
    "uk": {
        "Hello! I keep track of what friends spend together. Ask the one who made the event for an invitation link.": (
            "Привіт! Я пам’ятаю, хто скільки витратив у спільній події. Попросіть того, хто її створив, надіслати посилання-запрошення."
        ),
        "Every event has a pinned message at the top of this chat. Press a button there first.": (
            "Кожна подія має закріплене повідомлення вгорі чату. Спочатку натисніть кнопку під ним."
        ),
        "This button is too old. Use the newest message, or open the invitation link again.": (
            "Ця кнопка застаріла. Натисніть кнопку під останнім повідомленням або ще раз відкрийте посилання-запрошення."
        ),
        "This invitation doesn't work any more. Ask for a new one.": "Це запрошення більше не діє. Попросіть нове.",
        "You are invited to “{event}”. Who are you?": "Вас запросили до «{event}». Хто ви?",
        "Somebody else": "Мене тут немає",
        "What is your name? Others in the event will see it.": "Як вас звати? Ім’я побачать усі учасники.",
        "Somebody has this name already. Write another one.": "Таке ім’я вже є. Напишіть інше.",
        "Welcome, {name}! You are in “{event}” now. Everything you add here, the others see.": (
            "Вітаємо, {name}! Тепер ви в «{event}». Усе, що ви додасте, побачать інші."
        ),
        "You are in “{event}” already, as {name}.": "Ви вже в «{event}», як {name}.",
        "Add a purchase": "Додати покупку",
        "I paid somebody back": "Повернути борг",
        "Summary": "Підсумки",
        "My balance": "Мій баланс",
        "History": "Історія",
        "Menu": "Меню",
        "“{event}”": "«{event}»",
        "Spent together": "Витрачено разом",
        "To be even": "Щоб розрахуватися",
        "Everybody is even.": "Усі розрахувалися.",
        "Nothing is spent yet.": "Поки що нічого не витрачено.",
        "You paid {paid} and had {had}.": "Ви заплатили {paid}, ваша частка {had}.",
        "You get {amount} from {name}": "{name} поверне вам {amount}",
        "You give {amount} to {name}": "Ви віддаєте {amount} → {name}",
        "You are even with everybody.": "Ви нікому не винні, і вам ніхто не винен.",
        "{payer} paid {amount}": "{payer}: {amount}",
        "{payer} gave {receiver} {amount}": "{payer} → {receiver}: {amount}",
        "How much did you pay, and for what? Such as: 45.50 pizza": "Скільки ви заплатили і за що? Наприклад: 45.50 піца",
        "I don't understand the amount. Write it like this: 45.50 pizza": "Не розумію суму. Напишіть так: 45.50 піца",
        "This event has no currency {currency}. There are: {known}": "У події немає валюти {currency}. Є: {known}",
        "{amount}{note}\nWho shares it? Everybody pays the same.": "{amount}{note}\nНа кого ділимо? Усі платять порівну.",
        "Save": "Зберегти",
        "Cancel": "Скасувати",
        "Cancelled.": "Скасовано.",
        "Choose at least one person.": "Виберіть хоча б одну людину.",
        "Saved: {amount}{note}": "Записано: {amount}{note}",
        "Whom did you pay back?": "Кому ви повернули?",
        "How much did you give {name}? Such as: 45.50": "Скільки ви віддали? Кому: {name}. Наприклад: 45.50",
        "Saved: you gave {name} {amount}": "Записано: ви віддали {amount} → {name}",
        "Delete my last ones": "Видалити свої записи",
        "Which one is wrong?": "Який запис зайвий?",
        "You have added nothing yet.": "Ви ще нічого не додавали.",
        "Deleted: {what}": "Видалено: {what}",
        "Leave the event": "Вийти з події",
        "You will not see “{event}” any more. What you added stays. Leave?": (
            "Ви більше не бачитимете «{event}». Ваші записи залишаться. Вийти?"
        ),
        "Yes, leave": "Так, вийти",
        "You have left “{event}”.": "Ви вийшли з «{event}».",
        "Too fast. Wait a minute.": "Занадто швидко. Зачекайте хвилину.",
        "“{event}” is settled. You can still look at it.": "«{event}»: усі розрахувалися. Історію можна переглядати й далі.",
        "Something went wrong. Try again a little later.": "Щось пішло не так. Спробуйте трохи пізніше.",
    },
}


def say(language: Language, text: str, **values: object) -> str:
    return translate(TRANSLATIONS, language, text, values)
