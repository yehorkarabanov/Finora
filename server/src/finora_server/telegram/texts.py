"""What the bot says. The keys are the English texts, so a missing translation shows English."""

RUSSIAN = {
    "Hello! I keep track of what friends spend together. Ask the one who made the event for an invitation link.": (
        "Привет! Я помню, кто сколько потратил в общем событии. Попросите того, кто его создал, прислать ссылку-приглашение."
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
    "Other events": "Другие события",
    "Menu": "Меню",
    "settled": "рассчитались",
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
    "How much did you give {name}? Such as: 45.50": "Сколько вы отдали, {name}? Например: 45.50",
    "Saved: you gave {name} {amount}": "Записано: вы отдали {amount} → {name}",
    "Delete my last ones": "Удалить свои записи",
    "Which one is wrong?": "Какая из них лишняя?",
    "You have added nothing yet.": "Вы ещё ничего не добавляли.",
    "Deleted: {what}": "Удалено: {what}",
    "Leave the event": "Выйти из события",
    "You will not see “{event}” any more. What you added stays. Leave?": "Вы больше не увидите «{event}». Ваши записи останутся. Выйти?",
    "Yes, leave": "Да, выйти",
    "You have left “{event}”.": "Вы вышли из «{event}».",
    "Your events": "Ваши события",
    "Too fast. Wait a minute.": "Слишком быстро. Подождите минуту.",
    "“{event}” is settled. You can still look at it.": "«{event}»: все рассчитались. Историю можно смотреть и дальше.",
    "Something went wrong. Try again a little later.": "Что-то пошло не так. Попробуйте немного позже.",
}


def say(language: str, text: str, **values: object) -> str:
    return (RUSSIAN.get(text, text) if language == "ru" else text).format(**values)


def language_of(code: object) -> str:
    return "ru" if str(code or "").lower().partition("-")[0] == "ru" else "en"
