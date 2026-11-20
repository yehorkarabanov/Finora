# Вариант C: миграция на Navigation 3 + своя история у каждой вкладки

**Статус:** выбран и реализован 2026-11-20 (вариант A отклонён, [nav-a-nav2.md](nav-a-nav2.md)).
Действующая спецификация: [2026-11-20-nav3-migration-design.md](../superpowers/specs/2026-11-20-nav3-migration-design.md).
Замеры: [measurements.md](measurements.md). Изначально был запланирован для сравнения с A (2026-11-19).
Поведение: [tab-state.md](tab-state.md).

## Суть

Переводим навигацию с Navigation Compose 2 на **Jetpack Navigation 3**. Это новая библиотека Google
для Compose, и для Compose-приложений сейчас рекомендуют её.

- **Главная идея Nav3:** историю экранов приложение держит само, обычными списками ключей.
  `NavDisplay` эти списки только показывает.
- **Готовый рецепт:** у Google есть официальный рецепт ровно под наш случай, **Multiple back
  stacks** (nav3-recipes, `multiplestacks`). В нём:
    - своя история у каждой вкладки;
    - «exit through home»;
    - повторный тап через `Flow<NavKey>` reselect-событий;
    - состояние переживает поворот экрана и смерть процесса.
- **Документация:** скилл `navigation-3` в Android Studio
  (`references/.../navigation-3/migration-guide.md`, `recipes/multiple-backstacks.md`,
  `recipes/common-ui.md`).

## Как сейчас (что придётся мигрировать)

- **Один `NavHost`** в `ui/navigation/FinoraNavHost.kt`, **21 экран** (`composable(...)`).
- **Маршруты строковые** (`Routes.*` в `Destinations.kt`, с `navArgument`), не type-safe.
- **Аргументы экранов** читаются из `SavedStateHandle` по строковым ключам примерно в 10 ViewModel:
    - `TransactionsViewModel`: accountId, tagId, categoryId, types, filter;
    - `TransactionEditViewModel` и `TransferEditViewModel`: kind, operationId, duplicateOf,
      sourceAccountId;
    - `AccountDetailViewModel`, `CategoryEditViewModel`, `RecurringDetailViewModel`,
      `RecurringEditViewModel`, `CsvExportViewModel` и др.
- **ViewModel** создаются через `hiltViewModel()` (`androidx.hilt:hilt-navigation-compose` 1.4.0).
- **Возврат результата:** созданная категория передаётся в форму через
  `previousBackStackEntry?.savedStateHandle[CREATED_CATEGORY_ID_KEY]`.
- **Shell:**
    - `FinoraNavBar` с подсветкой по `tabFor(route)`;
    - `ROUTES_WITHOUT_BOTTOM_BAR`;
    - `ShellFabController` / `LocalShellFab`;
    - `MoreSheet`.
- **Анимация:** cross-fade по умолчанию (оставляем, пользователь её любит). В Nav3 переходы задаются
  через `transitionSpec` у `NavDisplay`.
- **Deep links:** не используются.

## Что сделать (план миграции)

1. **Type-safe маршруты в Nav2.** Этот шаг рекомендует сам гайд Google по миграции. Каждый
   `Routes.*` становится `@Serializable` data object или data class. Это снижает риск: экраны
   сначала переходят на типизированные ключи, приложение при этом работает на старом NavHost.
2. **Зависимости Nav3:**
    - `androidx.navigation3:navigation3-runtime` и `navigation3-ui`;
    - `androidx.lifecycle:lifecycle-viewmodel-navigation3` (ViewModel на запись истории);
    - Hilt-совместимый `hiltViewModel()` для Nav3: проверить актуальный артефакт и версию через
      `version_lookup`.
    - Убрать `navigation-compose` и `hilt-navigation-compose`, когда они перестанут использоваться.
3. **Ключи:** маршруты становятся `NavKey` (`@Serializable`). Аргументы передаются полями ключа, а
   не через `SavedStateHandle` по строкам. ViewModel получают ключ через assisted inject или
   фабрику, по рецепту Hilt + ViewModel из скилла.
4. **Состояние навигации** по рецепту `multiplestacks`:
    - `NavigationState`: история на каждую вкладку (`rememberNavBackStack`) плюс текущая вкладка;
    - `Navigator`: `navigate`, `goBack`, `onReselect`;
    - декораторы на каждую историю: `rememberSaveableStateHolderNavEntryDecorator` и
      `rememberViewModelStoreNavEntryDecorator`.
5. **Повторный тап:**
    - сбросить историю вкладки до корня;
    - отправить reselect-событие;
    - корень сбрасывает себя в состояние по умолчанию (как в варианте A);
    - если уже по умолчанию, ничего не делать.
6. **Подсветка вкладки** берётся из `navigationState.topLevelRoute`, а не из префикса маршрута. Это
   само решает открытый вопрос 1 в [tab-state.md](tab-state.md).
7. **Пресеты:** реализовать по решению открытого вопроса 2. В Nav3 подвоха Nav2 с `restoreState`
   нет: это просто изменение списка, например положить ключ с фильтром в историю нужной вкладки.
8. **Возврат результата** (`CREATED_CATEGORY_ID_KEY`): переделать по рецепту «Returning results as
   events/state» из скилла.
9. **Shell:**
    - `ROUTES_WITHOUT_BOTTOM_BAR` становится проверкой по типу ключа;
    - `MoreSheet` открывает экраны «Ещё» поверх текущей вкладки (см. открытый вопрос 3);
    - диалоги и шиты остаются обычными Compose-диалогами внутри экранов, как сейчас.
10. **Анимации:** перенести cross-fade (и поведение предиктивного «Назад») через `transitionSpec`/
    `popTransitionSpec` у `NavDisplay`.
11. **Снекбар «Фильтры сброшены · Отменить»:** последним шагом, как в A.

## Что известно заранее

- **Объём:** средний.
    - Затрагивает навигацию всего приложения: 21 экран, около 10 ViewModel с аргументами, возврат
      результата, Hilt.
    - Сами экраны (UI) почти не меняются.
- **Риск:** средний. Можно незаметно сломать аргументы или возврат результата на каком-то экране,
  поэтому нужен полный ручной прогон всех экранов.
- **По скорости ожидаем то же, что в A.** Nav3 тоже **не держит отрисованной** невидимую вкладку:
  сохраняются состояние и ViewModel, а UI при возврате собирается заново. Рецепт это прямо
  оговаривает: «retains state». Ожидаемая выгода не в скорости, а в архитектуре:
    - историю вкладок держим явно;
    - нет подвохов Nav2 с `restoreState` и аргументами;
    - проще делать адаптивные раскладки (list-detail/two-pane через Scenes) под планшеты и складные
      устройства;
    - это современный стандарт.
- **Порядок работ:** удобнее делать **после** A. A быстро даёт рабочее поведение и базовые замеры, C
  потом сравниваем с ним. Код reselect и сброса в корневых экранах из A переиспользуется.

## Проверка

- **Ручной прогон:** тот же чек-лист из [tab-state.md](tab-state.md), плюс полный прогон всех 21
  экрана (аргументы, «Назад», возврат категории в форму).
- **Тест:** UI-тест на ключевые сценарии вкладок. Юнит-тест на `Navigator`: в Nav3 это обычный класс
  со списками, его легко тестировать без UI.
- **Замер:** по методу из [tab-state.md](tab-state.md), раздел «Как сравниваем A и C».
