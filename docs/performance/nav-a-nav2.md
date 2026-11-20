# Вариант A: Navigation 2 + своя история у каждой вкладки

**Статус:** отклонён 2026-11-20, выбран Nav 3 ([вариант C](nav-c-nav3.md)). Реализован Nav 3, см.
[спецификацию](../superpowers/specs/2026-11-20-nav3-migration-design.md).
Документ оставлен как справка. Изначально был запланирован для сравнения с C (2026-11-19).
Поведение: [tab-state.md](tab-state.md).

## Суть

Остаёмся на текущей библиотеке, Navigation Compose 2.10.2. Включаем её штатную поддержку нескольких
историй (`saveState`/`restoreState`, есть с версии 2.4) и добавляем обработку повторного тапа.
Навигацию по экранам не переписываем.

## Как сейчас (то, что меняется)

`ui/navigation/FinoraNavHost.kt`, обработчик `onSelect` у `FinoraNavBar`:

```kotlin
// Always open the tab's root screen. Sub-screens opened earlier in the tab
// are discarded, not saved and restored.
navController.navigate(TopLevelDestination.entries[index].route) {
    popUpTo(navController.graph.findStartDestination().id)
    launchSingleTop = true
}
```

- **Нет `saveState`/`restoreState`.** Экраны вкладки при уходе удаляются: ViewModelStore очищается,
  сохранённое состояние выбрасывается.
- **Подсветка вкладки:** `selectedIndex = tabFor(route)?.ordinal`, определяется по префиксу маршрута
  (`Destinations.kt`).
- **Маршруты строковые** (`Routes.*`). Корень Транзакций зарегистрирован как
  `Routes.TRANSACTIONS_PRESET` с необязательными аргументами, корень Статистики так же
  (`STATISTICS_PRESET`).

## Что сделать

1. **Переход на другую вкладку:**
   ```kotlin
   navController.navigate(tab.route) {
       popUpTo(navController.graph.findStartDestination().id) { saveState = true }
       launchSingleTop = true
       restoreState = true
   }
   ```
   При уходе история вкладки (ViewModel, `rememberSaveable`, прокрутка, подстраница) сохраняется,
   при возврате восстанавливается. «Назад» с корня вкладки ведёт на Главную. С Главной «Назад»
   закрывает приложение: это `popUpTo(start)`, так и остаётся.
2. **Повторный тап по активной вкладке:**
    - если открыта подстраница, `navController.popBackStack(tabRootRoute, inclusive = false)`;
    - затем отправить корню вкладки событие «reselect», например через `SharedFlow` в shell или в
      общем holder.
    - Корень по событию сбрасывает себя в состояние по умолчанию:
        - **Транзакции:** `clearFilters()`, сортировка по умолчанию, прокрутка `scrollToItem(0)`;
        - **Аккаунты и Главная:** прокрутка наверх;
        - **Статистика:** её состояние по умолчанию (вкладка, период, выбор).
    - Если вкладка уже по умолчанию, ничего не делать. Состояние ViewModel не меняется, значит, нет
      и рекомпозиции.
3. **Подсветка вкладки** по истории, в которой лежит экран, а не по префиксу маршрута (см. открытый
   вопрос 1 в [tab-state.md](tab-state.md)). В Nav2 это значит смотреть корень текущей истории:
   через `currentBackStack`/`hierarchy`, либо хранить «текущую вкладку» в состоянии shell.
4. **Пресеты** (`Routes.transactions(filter)`, `transactionsForAccount`, `statisticsTab`):
   реализовать по решению открытого вопроса 2. Если выбран вариант (б), «переключить вкладку и
   подставить фильтр», учесть подвох Nav2: `restoreState = true` восстанавливает **старую** запись
   вкладки и игнорирует новые аргументы. Пресет придётся передавать событием в ViewModel, а не через
   аргументы маршрута, либо открывать без `restoreState`.
5. **Снекбар «Фильтры сброшены · Отменить»:** последним шагом. Shell `SnackbarHost` уже есть в
   `FinoraNavHost.kt`.

## Что известно заранее

- **Объём:** маленький. В основном `FinoraNavHost.kt` (`onSelect` и подсветка), плюс обработка
  reselect в 4 корневых экранах и их ViewModel.
- **Риск:** низкий. Аргументы экранов, `SavedStateHandle`, Hilt (`hiltViewModel()`) и возврат
  результата (`previousBackStackEntry?.savedStateHandle` для `CREATED_CATEGORY_ID_KEY`) не трогаем.
- **Чего не даёт:** при возврате на вкладку её UI всё равно собирается заново из готовых данных,
  потому что Nav2 не держит композицию невидимых экранов. По debug-замерам это около 50–70 мс первой
  раскладки, в release ожидаем заметно меньше. Это проверим замером.
- **Подвохи Nav2:**
    - `restoreState` и аргументы (см. п. 4);
    - `launchSingleTop` при повторном тапе ничего не делает сам по себе, поэтому reselect нужно
      ловить явно, сравнивая с текущей вкладкой до вызова `navigate`;
    - `popUpTo(start) { saveState = true }` при переходе на саму Главную сохраняет её же историю.
      Проверить, что «Главная → подстраница → тап Главная» работает как reselect.

## Проверка

- **Ручной прогон** чек-листа из таблицы в [tab-state.md](tab-state.md).
- **Тест:** инструментальный или Compose UI тест с `TestNavHostController` на ключевые сценарии (п.
  5–8 таблицы).
- **Замер:** по методу из [tab-state.md](tab-state.md), раздел «Как сравниваем A и C».
