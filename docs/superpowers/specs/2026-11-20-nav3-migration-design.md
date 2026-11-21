# Миграция на Navigation 3: история у каждой вкладки

**Статус:** реализовано 2026-11-20 (`a256637`…`54619fa`). Проверено 2026-11-21 на
`Medium_Phone_API_37.0`: полный `connectedDebugAndroidTest` зелёный (152 теста, включая
`FinoraNavDisplayTest`; заодно починены два устаревших `AnalyticsRepositoryTest`); смерть процесса
на R8-release (`am kill` на «Аккаунты → аккаунт»: экран, подсветка и история «Назад → Аккаунты →
Главная» восстановились, падений нет). Не сделано: ручной чек-лист из раздела 10.1. Замеры: [benchmark-2026-11-21.md](../../performance/benchmark-2026-11-21.md). Заменяет
вариант A (Navigation 2, отклонён).
Поведение вкладок: [tab-state.md](../../performance/tab-state.md). Дорожная карта:
[2026-11-20-performance-roadmap.md](../plans/2026-11-20-performance-roadmap.md).

## 1. Зачем

Сейчас при уходе с вкладки она выкидывается целиком. При возврате всё собирается с нуля: новая
ViewModel, около 20 SQL-запросов, пустой кадр. Это основной фриз при переключении вкладок.

Решили не чинить это на Navigation 2 (вариант A), а сразу перейти на Navigation 3:

- Приложение ещё не выпущено, совместимость держать не нужно.
- Nav 3 стабилен (1.2.x). У него есть официальные рецепты ровно под наш случай: несколько историй,
  аргументы ViewModel через Hilt, возврат результата.
- История вкладок становится обычными списками ключей, которыми владеем мы. Исчезают обходы Nav 2
  с `popUpTo` / `restoreState = false` (сейчас их 5 в `FinoraNavHost.kt`) и подсветка вкладки по
  префиксу маршрута.
- Аргументы экранов становятся типизированными. Сейчас это строковые ключи `SavedStateHandle` в 11
  ViewModel.

Скорость от самой миграции не вырастет: Nav 3, как и A, не держит скрытую вкладку отрисованной.
Выигрыш даёт сохранение ViewModel и истории, а затем кэш в репозиториях (Stage 4, раздел 9).

## 2. Цели, не-цели, анти-цели

**Цели**

1. Все 9 строк таблицы поведения из `tab-state.md` работают.
2. Каждый экран делает то же, что сейчас: кнопки, аргументы, «Назад», возврат созданной категории
   в форму, FAB, снекбары, шторка «Ещё».
3. Нижняя панель (`FinoraNavBar`), её вид, FAB, затухание снизу и cross-fade переходов выглядят
   точно так же, как сейчас.
4. Навигация покрыта юнит-тестами (логика историй) и одним инструментальным тестом (связка с
   `NavDisplay`), плюс полный ручной прогон на устройстве.
5. Снекбар «Фильтры сброшены · Отменить» последним шагом.
6. Готовая точка стыка для Stage 4 (кэш на 60 с, маппинг на `Default`).

**Не-цели**

- Адаптивные раскладки (list-detail, планшеты). Nav 3 их позволит позже, сейчас не делаем.
- Deep links. Их нет и сейчас.
- Сохранение фильтров экрана «Транзакции» при смерти процесса. Сейчас их тоже нет. История и
  `rememberSaveable` переживут смерть процесса, фильтры живут в ViewModel.
- Режим просмотра транзакции. Это отдельная задача, она идёт после миграции (реализована,
  `e1eebf6`…`2899c91`).
  Ключ `TransactionEdit` ей подходит как есть, меняется только его запись: она показывается
  оверлей-сценой поверх исходного экрана. Для этого здесь нужны две вещи: `sceneStrategies` в
  `FinoraNavDisplay` (5.5) и `showsBottomBar = true` у `TransactionEdit` (5.2).
- Кэш в репозиториях. Это Stage 4, отдельный план. Здесь описан только стык (раздел 9).

**Анти-цели** (провал, даже если «работает»)

- Нижняя панель или анимации выглядят иначе.
- Какой-то экран потерял аргумент или открывается пустым.
- Приложение падает, когда один экран открыт дважды (раздел 5.4).
- Двойной тап открывает экран два раза.
- Navigator с логикой, размазанной по экранам. Вся логика историй живёт в одном классе с тестами.
- Копипаста: одинаковые лямбды «добавить расход/доход/перевод» в трёх местах, одинаковая обвязка
  каждого экрана.

## 3. Решения (согласовано с пользователем)

| #  | Вопрос                                                                   | Решение                                                                                                                                                   |
|----|--------------------------------------------------------------------------|-----------------------------------------------------------------------------------------------------------------------------------------------------------|
| 1  | Nav 2 (A) или Nav 3                                                      | Nav 3, вариант A не делаем                                                                                                                                |
| 2  | Версия                                                                   | Последняя stable 1.2.x: **1.2.2**. Alpha 1.3 не берём                                                                                                     |
| 3  | Порядок                                                                  | Сначала type-safe ключи на Nav 2, потом Nav 3 (по гайду Google)                                                                                           |
| 4  | Какую вкладку подсвечивать                                               | Ту, в чьей истории лежит экран                                                                                                                            |
| 5  | Пресеты («транзакции этого аккаунта/тега/категории», статистика по тегу) | Подэкран **текущей** вкладки. Вкладку не переключаем, её сохранённые фильтры не трогаем                                                                   |
| 6  | Экраны «Ещё»                                                             | Шторка открывается только с Главной (`HomeHeader.kt:70`), значит это подэкраны Главной. Главная → «Ещё» → Категории → «Назад» → Главная → «Назад» → выход |
| 7  | Снекбар «Фильтры сброшены · Отменить»                                    | Последний шаг этой спецификации                                                                                                                           |
| 8  | Кэш (Stage 4)                                                            | `WhileSubscribed(60_000)` в репозиториях на `@ApplicationScope`, в ViewModel остаётся 5 с                                                                 |
| 9  | Маппинг (Stage 4)                                                        | `flowOn(Default)` в точке раздачи общего потока, диспетчер через Hilt                                                                                     |
| 10 | Период статистики                                                        | **Свой у каждого экрана** (корень Статистики, пресет Статистики, аналитика аккаунта) вместо общего `PeriodSelection`. Раздел 5.10                         |
| 11 | «Все транзакции» с Главной без выбранных аккаунтов                       | По общему правилу: подэкран Главной с пустым фильтром и «Назад». Особого случая в навигации нет                                                           |

Обоснование пункта 5: гайдлайны Android и Material (нижняя панель для перехода между разделами,
контент для перехода вглубь; состояние вкладок сохраняется; «Назад» по истории). Так же делают
Instagram и Google Play.

## 4. Как сейчас (что меняем)

- `ui/navigation/FinoraNavHost.kt` (465 строк): shell (панель, FAB, снекбар, «Ещё») и `NavHost` на
  21 `composable(...)` в одном файле.
- `ui/navigation/Destinations.kt`: строковые `Routes.*`, `TopLevelDestination`, `tabFor(route)`
  по префиксу.
- Аргументы из `SavedStateHandle` по строкам: `TransactionsViewModel`, `TransactionEditViewModel`,
  `TransferEditViewModel`, `AccountDetailViewModel` и `AccountEditViewModel`
  (`AccountViewModels.kt`), `CategoryEditViewModel`, `RecurringDetailViewModel`,
  `RecurringEditViewModel`, `CsvExportViewModel`, `StatisticsViewModel` (`tagId`, `tab`),
  `AccountAnalyticsViewModel`.
- `DashboardViewModel` и `StatisticsViewModel` ещё и **сохраняют своё UI-состояние** в
  `SavedStateHandle`: Главная только период (`DashboardViewModel.kt:220`, выбор аккаунтов живёт
  только в памяти), Статистика вкладку, аккаунты, сравнение, путь, фильтр тегов и меру. Это
  остаётся (раздел 5.6).
- Период Статистики **общий на приложение**: `PeriodSelection` (`data/repo/PeriodSelection.kt`,
  `@Singleton`) через `AnalyticsEnvironment`. Его делят корень Статистики, пресет Статистики и
  аналитика аккаунта. Живёт только в памяти: после смерти процесса «Этот месяц». Меняем (решение 10,
  раздел 5.10).
- Возврат категории: `previousBackStackEntry?.savedStateHandle[CREATED_CATEGORY_ID_KEY]` в
  `CategoryNew` и `getStateFlow` в двух ViewModel формы.
- `ROUTES_WITHOUT_BOTTOM_BAR`: набор строк.
- Повторный тап по вкладке: открывает корень заново, всё теряется.
- Маршрут `transactions?...&types={types}` нигде не строится (мёртвый аргумент). Удаляем.
- Тесты: `RoutesTest`, `TabSelectionTest` проверяют строки, их заменят тесты ключей и Navigator.
- Восстановление из бэкапа **перезапускает процесс** (`ProcessRestarter`). Поэтому вопрос «общие
  потоки после замены базы» (Review Focus 3) снимается сам. Проверяем только руками.

## 5. Архитектура

### 5.1 Файлы

Отдельный Gradle-модуль **не делаем** (моё решение). Навигация зависит от всех экранов, а модуль
`:app` один. Модуль добавил бы сборочную сложность без пользы. Делим по файлам и пакетам:

```
ui/navigation/
  FinoraRoute.kt          // все ключи (sealed), Tab
  FinoraNavigator.kt      // логика историй, без Compose: тестируется на JVM
  NavigationState.kt      // rememberNavigationState: сохранение историй и текущей вкладки
  FinoraNavDisplay.kt     // NavDisplay + декораторы + уникальные contentKey
  NavTransitions.kt       // cross-fade, один объект на все три вида перехода
  TabReselect.kt          // контракт сброса корня вкладки и эффект для корневых экранов
  FinoraShell.kt          // то, что сейчас в FinoraShell: панель, FAB, снекбар, «Ещё»
  entries/
    DashboardEntries.kt   // EntryProviderScope-расширения по разделам
    TransactionsEntries.kt
    AccountsEntries.kt
    StatisticsEntries.kt
    MoreEntries.kt        // категории, теги, повторяющиеся, настройки, данные
  ShellFab.kt, MoreSheet.kt, ShellViewModel.kt   // без изменений по смыслу
```

`FinoraNavHost.kt` и `Destinations.kt` удаляются после шага 2.

### 5.2 Ключи

Один sealed-тип, все ключи `@Serializable` (сохранение истории при смерти процесса):

```kotlin
@Serializable
sealed interface FinoraRoute : NavKey {
    /** Полноэкранные формы со своей нижней кнопкой прячут нижнюю панель. */
    val showsBottomBar: Boolean get() = true
}

/** Корни вкладок. */
@Serializable sealed interface TabRoot : FinoraRoute
@Serializable data object DashboardRoute : TabRoot
@Serializable data object TransactionsRoute : TabRoot
@Serializable data object AccountsRoute : TabRoot
@Serializable data object StatisticsRoute : TabRoot

// Пресеты: тот же экран, но подэкраном текущей вкладки.
@Serializable data class TransactionsPreset(val filter: String /* FilterCodec */) : FinoraRoute
@Serializable data class StatisticsPreset(val tab: StatsTab, val tagId: Long? = null,
    val period: String? = null /* PeriodStateCodec, раздел 5.10 */) : FinoraRoute

@Serializable data class TransactionNew(val kind: EditorMode = EXPENSE, val duplicateOf: Long? = null,
    val sourceAccountId: Long? = null) : FinoraRoute { override val showsBottomBar get() = false }
@Serializable data class TransactionEdit(val id: Long, val kind: EditorMode? = null) : FinoraRoute { /* true: оверлей поверх исходного экрана, панель не прячем */ }
@Serializable data object AccountNew : FinoraRoute { /* false */ }
@Serializable data class AccountDetail(val id: Long) : FinoraRoute
@Serializable data class AccountEdit(val id: Long) : FinoraRoute { /* false */ }
@Serializable data class AccountAnalytics(val accountId: Long, val period: String? = null) : FinoraRoute
@Serializable data object Categories : FinoraRoute
@Serializable data class CategoryNew(val type: CategoryType, val parentId: Long? = null) : FinoraRoute { /* false */ }
@Serializable data class CategoryEdit(val id: Long) : FinoraRoute { /* false */ }
@Serializable data object Tags : FinoraRoute
@Serializable data object Recurring : FinoraRoute
@Serializable data object RecurringNew : FinoraRoute { /* false */ }
@Serializable data class RecurringDetail(val id: Long) : FinoraRoute
@Serializable data class RecurringEdit(val id: Long) : FinoraRoute { /* false */ }
@Serializable data object Settings : FinoraRoute
@Serializable data object Data : FinoraRoute
@Serializable data class DataCsv(val filter: String) : FinoraRoute
```

- **Фильтр в ключе хранится строкой `FilterCodec`**, а не `TransactionFilter`. `FilterCodec`
  уже есть и протестирован, а аннотации сериализации в `domain` не нужны (там есть тесты
  чистоты слоя). Ключ даёт удобные фабрики:
  `TransactionsPreset.of(filter)`, `TransactionsPreset.forAccount(id)` / `forTag` / `forCategory`
  через существующий `FilterScope.preset(...)`. Так три разных формы пресета сводятся к одной.
- **Строки `"EXPENSE"`, `"TRANSFER"` уходят:** `kind` становится `EditorMode`, `type` становится
  `CategoryType`. Перечисления kotlinx.serialization сериализует без аннотаций. Если
  `EditorMode.fromArg` больше никто не вызывает, удалить его (`EditorModeTest` обновить).
- `showsBottomBar` заменяет `ROUTES_WITHOUT_BOTTOM_BAR`. Это свойство ключа, проверяется
  компилятором.
- `Tab` (бывший `TopLevelDestination`) остаётся enum с иконками и подписями и получает поле
  `root: TabRoot`. Порядок вкладок не меняется.
- Экраны о ключах не знают: получают колбэки, как сейчас (превью и тесты экранов не трогаются).
  Ключи знает только `entries/*`.

### 5.3 Navigator: правила историй

`FinoraNavigator` это обычный класс без Compose. Он держит 4 истории (`NavBackStack` на вкладку)
и текущую вкладку. Основа: рецепт `multiple-backstacks` и шаг 3 гайда миграции.

| Метод                        | Что делает                                                                                                                                                                                                                           |
|------------------------------|--------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| `navigate(route)`            | Кладёт ключ наверх истории **текущей** вкладки. Так работают все подэкраны, пресеты и экраны «Ещё». Особых случаев нет                                                                                                               |
| `replaceTop(route)`          | Заменяет верхний ключ. Нужно для «Дублировать» (сейчас `popUpTo(TRANSACTION_EDIT) { inclusive = true }`)                                                                                                                             |
| `goBack()`                   | Если в истории вкладки больше одного ключа, снимает верхний. Если это корень не-Главной, переключает на Главную (история той вкладки сохраняется). С корня Главной `NavDisplay` не вызывает `onBack`, и система закрывает приложение |
| `selectTab(tab)`             | Если это другая вкладка, делает её текущей (её история на месте). Если текущая, вызывает `reselect(tab)`                                                                                                                             |
| `reselect(tab)`              | Снимает историю вкладки до корня и отправляет корню событие «сбросься» (раздел 6)                                                                                                                                                    |
| `currentTab`, `currentRoute` | Для подсветки вкладки и `showsBottomBar`                                                                                                                                                                                             |

На экран выводятся записи «история Главной + история текущей вкладки», если текущая не Главная.
Это и есть «exit through home» из рецепта: Главная → Аккаунты → Транзакции даёт Главная +
Транзакции, а история Аккаунтов хранится, но не показывается.

Эти правила покрывают строки 1–3 и 6–8 таблицы `tab-state.md`. Строки 4–5 покрывает раздел 6.

### 5.4 Уникальные ключи записей (важно)

Nav 3 различает записи по `contentKey`, по умолчанию это `key.toString()`. У нас есть два случая,
когда один и тот же ключ окажется в списке дважды:

1. **В одной истории:** транзакция → повторяющийся платёж → та же транзакция (`TransactionEdit` →
   `RecurringDetail` → `TransactionEdit`). Nav 2 это позволяет.
2. **В двух историях сразу:** `AccountDetail(5)`, открытый с Главной и из Аккаунтов. На экран
   выводятся обе истории одним списком.

Одинаковый `contentKey` даёт падение `SaveableStateHolder` и общую ViewModel на два экрана.

**Решение:** в `FinoraNavDisplay` каждая история перед декорированием превращается в список
обёрток `ScopedKey(tab, index, route)` с `contentKey = "$tab/$index/$route"`. Обёртка не
сохраняется: сохраняется сама `NavBackStack`. Обёртку строим на лету из неё. Ключ стабилен,
потому что история меняется только с конца. Он одинаков и после смерти процесса, так что
`rememberSaveable` восстанавливается.

Если в процессе реализации появится штатный способ задать `contentKey` для экземпляра записи в
1.2.2, можно взять его. Требование остаётся: оба сценария выше покрыты тестом (раздел 10).

### 5.5 Декораторы и NavDisplay

- У **каждой** истории свои декораторы: `rememberSaveableStateHolderNavEntryDecorator` и
  `rememberViewModelStoreNavEntryDecorator`. Рецепт кладёт только первый, но нам нужен и второй:
  ViewModel скрытой вкладки должна жить, пока её ключ в истории. Это строка 6 таблицы. Тестом
  проверить, что ViewModel скрытой вкладки не очищается, а снятой с истории очищается.
- Переходы: `NavTransitions` задаёт `transitionSpec`, `popTransitionSpec` и
  `predictivePopTransitionSpec` **явно и одинаково**: `fadeIn(tween(700)) togetherWith
  fadeOut(tween(700))`. Значения сверить с исходником `NavHost` 2.10.2 до удаления Nav 2. На
  значения по умолчанию у `NavDisplay` не полагаемся: так переключение вкладки, «Назад» и
  предиктивный жест выглядят как сейчас, независимо от того, как `NavDisplay` решит, вперёд это
  или назад.
- `sceneStrategies = listOf(DialogSceneStrategy())`. Запись с `DialogSceneStrategy.dialog(...)` в
  метаданных рисуется оверлеем, исходные записи под ней остаются отрисованными. Сейчас так
  показывается только `TransactionEdit` (режим просмотра, отдельная спецификация). Стратегия
  оверлейная, поэтому стоит в списке первой.
- `FinoraNavDisplay` принимает `entryProvider` параметром. В приложении туда передаются
  `entries/*`, а в инструментальном тесте фейковые экраны, без Hilt и базы.

### 5.6 ViewModel и Hilt

- Артефакт `androidx.hilt:hilt-navigation-compose` заменяем на
  `androidx.hilt:hilt-lifecycle-viewmodel-compose` 1.4.0. Импорт:
  `androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel`. Он работает и с Nav 2 (шаг 1), и с
  Nav 3 (шаг 2).
- ViewModel с аргументами переходят на assisted injection по рецепту:

```kotlin
@HiltViewModel(assistedFactory = AccountDetailViewModel.Factory::class)
class AccountDetailViewModel @AssistedInject constructor(
    @Assisted private val route: AccountDetail,
    private val accounts: AccountRepository,
) : ViewModel() {
    @AssistedFactory interface Factory { fun create(route: AccountDetail): AccountDetailViewModel }
}
```

В записи: `hiltViewModel<VM, VM.Factory> { it.create(key) }`. Это делается одной обёрткой
`keyedViewModel(key)`, чтобы не повторять её в 11 местах.

- ViewModel, которой нужен и ключ, и сохранение состояния (`StatisticsViewModel`, при желании
  `DashboardViewModel`), получает **оба**: `@Assisted route` и обычный `SavedStateHandle`. Ключ
  даёт стартовые значения, `SavedStateHandle` хранит то, что пользователь поменял. Так проверка
  `savedState.get<Long>("tagId")` превращается в `route.tagId`.
- Экраны продолжают принимать `viewModel` параметром со значением по умолчанию. В entries он
  передаётся явно.
- ViewModel без аргументов (`DashboardViewModel`, `AccountsViewModel`, `TagsViewModel` и
  остальные) остаются как есть, меняется только импорт `hiltViewModel`.
- Форма транзакции создаёт **две** ViewModel на одной записи (`TransactionEditScreen.kt:73-74`:
  `TransactionEditViewModel` и `TransferEditViewModel`), и обе принимают и `TransactionNew`, и
  `TransactionEdit`. Поэтому их фабрики принимают не ключ, а общий `EditorArgs(mode, operationId,
  duplicateOf, sourceAccountId)`, который строится из любого из двух ключей одной функцией.
- Транзакции: корень (`TransactionsRoute`) и пресет (`TransactionsPreset`) рисуются одним экраном
  с разными ViewModel. У корня пустой фильтр, у пресета фильтр из ключа. ViewModel получает
  стартовый фильтр одним параметром `initialFilter: TransactionFilter`, а не «ключ того или
  иного типа». Тот же приём для `StatisticsRoute` / `StatisticsPreset`.

### 5.7 Возврат созданной категории

- `CategoryNew` получает поле `returnResult: Boolean = false`. Форма транзакции открывает его с
  `true`, `RecurringEdit` и экран Категорий с `false`. Только при `true` после создания экран
  отправляет `CreatedCategory(id)` через event bus, потом вызывает `goBack()`. Иначе событие,
  которое никто не заберёт, повисло бы в шине, и форма транзакции ниже по истории подхватила бы
  чужую категорию позже (моё решение по замечанию ревью). Форма транзакции принимает событие через
  `ResultEffect` и вызывает
  `viewModel.onCategoryCreated(id)`. Метод появляется в обеих ViewModel вместо
  `savedStateHandle.getStateFlow(CREATED_CATEGORY_ID_KEY)`, логика выбора категории внутри не
  меняется.
- Источник: шаг 4.2 гайда миграции (`rememberResultEventBusNavEntryDecorator`,
  `LocalResultEventBus`, `ResultEffect`). Проверить, что API есть в 1.2.2. Если нет, скопировать
  `ResultEventBus` из рецепта «Returning results as events». Шина одна на всё приложение.
- Сейчас `RecurringEdit` открывает создание категории, но созданную категорию **не** подхватывает.
  Поведение сохраняем, расширение не делаем.
- Предупреждение гайда: событие не переживает смерть процесса. Окно между «отправил» и «получил»
  длиной в один кадр, так что приемлемо.

### 5.8 Shell

- Разметка, `FinoraNavBar`, `BottomFade`, `ShellFabHost`, `SnackbarHost`, отступы
  (`ShellContentBottomPaddingDp`, `shellSnackbarBottom`) переносятся **без изменений**. Меняется
  только источник данных:
    - `selectedIndex = navigator.currentTab.ordinal` вместо `tabFor(route)`;
    - `showBottomBar = navigator.currentRoute.showsBottomBar`;
    - `onSelect = navigator::selectTab`.
- `MoreSheet` вызывает `navigator.navigate(route)`. Строки маршрутов в `MoreSheet` меняются на
  ключи.
- **Защита от двойного тапа:** навигация из экрана срабатывает только в состоянии `RESUMED`. Так
  делает рецепт через `dropUnlessResumed`. Делается одной обёрткой: в записи берётся
  `rememberNavigate()`, которая возвращает `(FinoraRoute) -> Unit` с этой проверкой. Это не
  копируется в каждый колбэк.
- **Повторяющиеся колбэки:** «добавить расход / доход / перевод» сейчас одинаково расписаны на
  Главной, в Транзакциях и в деталях аккаунта. Они сводятся в `AddOperationActions(onExpense,
  onIncome, onTransfer)` и одну фабрику с необязательным `sourceAccountId`. Переход к транзакции
  из любого списка сводится к `TransactionItem.editRoute()` (сейчас `openRoute`).

### 5.9 Пресеты на экране

Пресет теперь подэкран, у него должна быть кнопка «Назад»:

- `TransactionsScreen` и `StatisticsScreen` получают необязательный `onBack: (() -> Unit)? = null`.
  Если он задан, в `TitleRow` / `StatsTopBar` перед заголовком стоит тот же
  `RoundIconButton(AppIcons.Back)`,
  что в `OrganizeTopBar`. Новых компонентов не делаем.
- Заголовок не меняется. Активный фильтр и так виден в `FilterBar`.
- Нижняя панель на пресете видна (это подэкран, как детали аккаунта). Подсвечена текущая вкладка.
- FAB на пресете Транзакций остаётся, как сейчас.

### 5.10 Свой период у экранов статистики (решение 10)

Сейчас период один на приложение, и смена в одном экране меняет его во всех. Делаем как с
фильтрами транзакций: у каждого экрана свой.

- **`PeriodSelection` удаляется.** Его операции (`select`, `setCustom`, `set`, `shift`)
  переезжают в `PeriodHolder`: небольшой класс в `ui/analytics`, который создаёт каждая
  ViewModel, которой нужен период (`StatisticsViewModel`, `AccountAnalyticsViewModel`). Один
  компонент вместо копий логики в двух ViewModel.
- **`PeriodHolder` сохраняет период в `SavedStateHandle`** своей ViewModel через
  `PeriodStateCodec` (строка, тот же подход, что `HomePeriod.toSaved()` на Главной). Побочный
  плюс: период переживает смерть процесса, сейчас он сбрасывается на «Этот месяц».
- **`AnalyticsEnvironment.observe(period: Flow<PeriodState>)`** принимает период параметром, а
  не читает синглтон. Методы смены периода из него уходят: состояние меняет только он сам (`R1` в
  его KDoc остаётся верным). `DashboardViewModel` использует свой `HomePeriod`. Если ей
  из окружения нужен период, она передаёт поток со значением по умолчанию. Исполнитель
  проверяет, читает ли Главная `env.period`.
- **Стартовый период.** Экран, открытый из другого экрана статистики, начинает с периода того
  экрана, дальше живёт сам:
    - Статистика → аналитика аккаунта: `AccountAnalytics(id, period = текущий)`;
    - детали аккаунта → аналитика аккаунта, Теги → «Анализ»: `period = null`, то есть «Этот месяц».
      Сейчас там показывался последний выбранный где угодно период. Это сознательное изменение:
      следствие изоляции.
    - пресеты транзакций уже несут даты в фильтре, их это не касается.
- **Повторный тап** по Статистике сбрасывает только её собственный период (раздел 6). Открытые
  пресеты и аналитика не меняются.
- **Тесты:** `PeriodStateCodecTest` (туда-обратно для всех `PeriodKind` и произвольного
  диапазона), `PeriodHolderTest` (операции и сохранение в `SavedStateHandle`), тест
  `StatisticsViewModel`: смена периода в одном экземпляре не меняет другой.

## 6. Повторный тап и сброс (строки 4–5)

**Состояние по умолчанию** это то, что вкладка показывает при свежем запуске (определение из
`tab-state.md`).

Контракт для корневых ViewModel (`TabReselect.kt`):

```kotlin
interface ResettableTab {
    /** Сбрасывает к состоянию по умолчанию. Возвращает снимок для «Отменить», или null, если
     *  сбрасывать было нечего: тогда ничего не меняется и ничего не перерисовывается. */
    fun resetToDefault(): TabSnapshot?
    fun restore(snapshot: TabSnapshot)
}
```

| Корень                               | Что сбрасывается                                                                                                               |
|--------------------------------------|--------------------------------------------------------------------------------------------------------------------------------|
| Главная (`DashboardViewModel`)       | период к текущему (`HomePeriod.current(DAYS, today)`), выбор аккаунтов к пустому                                               |
| Транзакции (`TransactionsViewModel`) | фильтр, поиск (и поле ввода на экране), сортировка к `DATE_DESC`                                                               |
| Аккаунты                             | только прокрутка (фильтров нет), `ResettableTab` не нужен                                                                      |
| Статистика (`StatisticsViewModel`)   | контролы к значениям по умолчанию: вкладка, аккаунты, сравнение, путь, фильтр тегов, мера, и свой период (5.10) к «Этот месяц» |

Что именно считается «по умолчанию», задаёт сама ViewModel той же функцией, что строит
стартовое состояние. Так «по умолчанию» и «свежий запуск» не разъедутся.

**Как доходит событие.** `reselect(tab)` сначала снимает историю до корня. Корень в этот момент
ещё не отрисован, поэтому событие **нельзя** терять. Кладём его в канал вкладки с
`Channel.CONFLATED`, а не в `SharedFlow` без буфера, как в рецепте. Корень забирает его, когда
появится на экране.

**Эффект на корневом экране:** один composable `TabReselectEffect(tab, listState, resettable)`.
Он прокручивает список наверх (если не наверху) и вызывает `resetToDefault()`. Если снимок не
`null`, отдаёт его в shell для снекбара (шаг 5). Подключается одной строкой в каждом из четырёх
корней.

**Строка 4:** если всё и так по умолчанию, `resetToDefault()` возвращает `null`, прокрутка уже
наверху. Ни одно состояние не меняется, значит, ничего не перерисовывается. Тест проверяет, что
`state` не выдаёт новое значение.

## 7. Снекбар «Фильтры сброшены · Отменить» (последний шаг)

- Показывается в существующем `SnackbarHost` shell, только если `resetToDefault()` вернул снимок.
  То есть сброс реально что-то поменял. Одной прокрутки наверх для снекбара мало.
- «Отменить» вызывает `restore(snapshot)` у той же ViewModel. История вкладки не
  восстанавливается (подэкран остаётся закрытым): отменяются только фильтры.
- Если пользователь ушёл с вкладки, снекбар закрывается, снимок отбрасывается.
- Строки: `tab_reset_filters` («Фильтры сброшены»), `action_undo` («Отменить») во всех локалях
  приложения. Если `action_undo` уже есть, переиспользовать.

## 8. Зависимости

Проверено `version_lookup` 2026-11-20.

**Добавить**

| Артефакт                                                  | Версия                                      |
|-----------------------------------------------------------|---------------------------------------------|
| `androidx.navigation3:navigation3-runtime`                | 1.2.2                                       |
| `androidx.navigation3:navigation3-ui`                     | 1.2.2                                       |
| `androidx.lifecycle:lifecycle-viewmodel-navigation3`      | 2.11.1 (через `lifecycle`)                  |
| `androidx.hilt:hilt-lifecycle-viewmodel-compose`          | 1.4.0                                       |
| `androidx.compose.ui:ui-test-junit4` + `ui-test-manifest` | из BOM, только для теста `FinoraNavDisplay` |

**Удалить** (после шага 2): `androidx.navigation:navigation-compose`,
`androidx.hilt:hilt-navigation-compose`.

**Обновить** (шаг 0, отдельный коммит до миграции):

| Версия в `libs.versions.toml` | Сейчас     | Stable                                                                                                                         |
|-------------------------------|------------|--------------------------------------------------------------------------------------------------------------------------------|
| `composeBom`                  | 2026.09.00 | **2026.11.01**                                                                                                                 |
| `lifecycle`                   | 2.11.0     | **2.11.1**                                                                                                                     |
| `ksp`                         | 2.3.13     | **2.3.14**                                                                                                                     |
| `serialization`               | 1.12.0     | **1.13.0**                                                                                                                     |
| `paging`                      | 3.3.6      | **3.5.3**. Две минорные версии, отдельным коммитом. Прочитать release notes, прогнать тесты Paging и вручную список транзакций |

Уже последние stable: AGP 9.5.1, Kotlin 2.4.21, Hilt 2.60.1, activity 1.13.0, Room 2.8.5,
WorkManager 2.12.0, core-ktx 1.19.1, coroutines 1.11.0, Turbine 1.2.1, androidx.test.

Требования Nav 3: `compileSdk` ≥ 36 (у нас 37), плагин `kotlin.serialization` уже подключён.
Предиктивный «Назад» при `targetSdk` 37 включён по умолчанию, и `NavDisplay` его поддерживает.

## 9. Стык со Stage 4 (кэш)

Stage 4 идёт **после** этой миграции по своему плану. Тогда видно, что дал каждый шаг. Что должно
совпасть:

- После миграции ViewModel вкладки живёт, пока её ключ в истории. Её
  `stateIn(WhileSubscribed(5_000))`
  отписывается через 5 с скрытости. При возврате подписывается снова. Без Stage 4 запросы снова
  идут в базу (Review Focus 1). Это ожидаемо, зафиксировать в `measurements.md`.
- Stage 4: `@ApplicationScope CoroutineScope` (`SupervisorJob()` + `@DefaultDispatcher`) и
  `@DefaultDispatcher CoroutineDispatcher` в новом `di/CoroutinesModule.kt`. В репозиториях:
  `flowOn(defaultDispatcher)` → `shareIn(appScope, WhileSubscribed(60_000), replay = 1)` для
  `AccountRepository.observeAll()`, `CategoryRepository.observeAll()`,
  `TagRepository.observeAll()` / `observeAllWithUsage()`, `SettingsRepository.displayCurrency`,
  `RateRepository.observeTable()`.
- Итог обоих шагов: переход на сохранённую вкладку при неизменных данных не запускает SQL, и до
  5 с, и до 60 с. Это проверка Stage 4, не этой спецификации.
- После восстановления из бэкапа процесс перезапускается, общие потоки умирают вместе с ним.
  Рестарт потоков не нужен.

## 10. Шаги и проверка

Каждый шаг заканчивается рабочим приложением, зелёными `testDebugUnitTest` и `lint` и ручным
смоук-тестом. Коммит на каждый шаг.

### Шаг 0. Версии библиотек

Обновления из раздела 8 (Paging отдельным коммитом). **Проверка:** все тесты, release-сборка
запускается, список транзакций прокручивается и подгружается.

### Шаг 1. Type-safe ключи на Nav 2

- `FinoraRoute.kt` с ключами из 5.2. `NavHost` переходит на `composable<K>` и `toRoute<K>()`.
  `Routes`, `navArgument`, мёртвый `types` удаляются.
- ViewModel переходят на assisted injection (5.6), `hiltViewModel` уже из нового артефакта
  (`creationCallback` работает и с Nav 2).
- `ROUTES_WITHOUT_BOTTOM_BAR` → `showsBottomBar`. Подсветка пока по-старому, через
  `hasRoute` на типах.
- **Тесты:** `FinoraRouteTest`: каждый ключ проходит сериализацию туда-обратно (это нужно для
  сохранения истории). Фабрики пресетов дают тот же фильтр, что сейчас `FilterScope.preset`.
  `showsBottomBar` = false ровно у 7 форм (`TransactionEdit` не среди них: он оверлей). `RoutesTest`
  и `TabSelectionTest` удаляются,
  их смысл переходит сюда и в `FinoraNavigatorTest`.
- **Вручную:** открыть каждый из 21 экрана, с каждым видом аргумента (раздел 10.1, колонка
  «аргументы»).

### Шаг 2. Navigation 3

- `NavigationState.kt`, `FinoraNavigator.kt`, `FinoraNavDisplay.kt`, `NavTransitions.kt`,
  `entries/*`, `FinoraShell.kt`, возврат категории (5.7), пресеты с «Назад» (5.9),
  `rememberNavigate()`, `AddOperationActions`.
- Удаление Nav 2: `FinoraNavHost.kt`, `Destinations.kt`, зависимости, все импорты
  `androidx.navigation.*`.
- **Юнит-тесты `FinoraNavigatorTest`** (JVM, `NavBackStack` создаётся напрямую):
    - `navigate` кладёт в историю текущей вкладки, пресет не меняет вкладку (решение 5);
    - экран «Ещё» с Главной лежит в истории Главной (решение 6);
    - `goBack` с подэкрана, с корня не-Главной (→ Главная, история той вкладки цела), с корня
      Главной (ничего не делает);
    - строки 7 и 8 таблицы: Аккаунты → аккаунт → Главная → Аккаунты показывает аккаунт;
      → Главная → «Назад» выходит;
    - `selectTab` на текущую вкладку вызывает `reselect`; `reselect` снимает до корня и кладёт
      событие, которое можно забрать после (CONFLATED);
    - `replaceTop` для «Дублировать»;
    - видимые записи: «Главная + текущая», при текущей Главной только она.
- **Инструментальный тест `FinoraNavDisplayTest`** (фейковые экраны):
    - `TransactionEdit(1)` → `RecurringDetail` → `TransactionEdit(1)` не падает, «Назад»
      возвращает к правильному экземпляру со своим `rememberSaveable`;
    - `AccountDetail(5)` в истории Главной и Аккаунтов сразу, переключение туда-обратно не падает;
    - `rememberSaveable` на корне скрытой вкладки переживает переключение и поворот;
    - ViewModel скрытой вкладки та же после возврата, снятой с истории очищается (`onCleared`).
- **Вручную:** весь раздел 10.1.

### Шаг 3. Свой период у экранов статистики

Раздел 5.10. **Тесты** оттуда же. **Вручную:** период в пресете Статистики и в аналитике
аккаунта меняется независимо от вкладки Статистика; из Статистики в аналитику аккаунта приходит
её период; период переживает `am kill`.

### Шаг 4. Повторный тап и сброс

`ResettableTab` в трёх ViewModel, `TabReselectEffect` в четырёх корнях. **Тесты:** для каждой
ViewModel: `resetToDefault` из изменённого состояния даёт состояние свежего
запуска и снимок, `restore(snapshot)` возвращает прежнее, из состояния по умолчанию возвращает
`null` и `state` ничего нового не выдаёт (Turbine). **Вручную:** строки 4 и 5 на каждой из 4
вкладок.

### Шаг 5. Снекбар «Фильтры сброшены · Отменить»

Раздел 7. **Вручную:** снекбар появляется только при реальном сбросе, «Отменить» возвращает
фильтры, при уходе с вкладки снекбар исчезает.

### Шаг 6. Документы

- `tab-state.md`: открытые вопросы 1–3 закрыть решениями 4–6.
- `nav-a-nav2.md`: статус «отклонён 2026-11-20, выбран Nav 3», ссылка сюда.
- `nav-c-nav3.md`: ссылка сюда как на действующую спецификацию.
- Дорожная карта: Stage 3 (вариант A) и Stage 6 (C на отдельной ветке) заменить одним «Stage 3:
  Nav 3 по этой спецификации». Stage 5 (снекбар) входит в него. Stage 4 идёт после.
  Review Focus 3 закрыть (процесс перезапускается).
- Замеры по методу `tab-state.md` («Как сравниваем»): warm/cold переключение, release-сборка,
  записать в `measurements.md` до и после.

### 10.1 Ручной чек-лист на устройстве

Release и debug, эмулятор с той же базой, что для замеров.

**Таблица поведения:** все 9 строк `tab-state.md`.

**Каждый экран** (открыть, проверить аргумент, «Назад», нижняя панель видна или скрыта как
сейчас):

| Экран                                | Откуда открыть                                                                                                                                               | Аргументы / что проверить                                                                                                                                                     |
|--------------------------------------|--------------------------------------------------------------------------------------------------------------------------------------------------------------|-------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| Главная                              | запуск                                                                                                                                                       | FAB, «Ещё», переходы ко всем экранам ниже                                                                                                                                     |
| Транзакции (корень)                  | вкладка                                                                                                                                                      | фильтры, поиск, сортировка, экспорт CSV с текущим фильтром                                                                                                                    |
| Транзакции (пресет)                  | Главная «Все» (и без выбранных аккаунтов: подэкран с пустым фильтром, решение 11), детали аккаунта «Все», статистика, теги «Показать», категории «Проверить» | фильтр подставлен, есть «Назад», вкладка не переключилась, фильтры корня не тронуты                                                                                           |
| Аккаунты                             | вкладка                                                                                                                                                      | FAB, перевод                                                                                                                                                                  |
| Новый аккаунт / правка               | Аккаунты, детали                                                                                                                                             | сохранение возвращает назад, панели нет                                                                                                                                       |
| Детали аккаунта                      | Аккаунты, Главная                                                                                                                                            | расход, доход, перевод с этим аккаунтом, статистика аккаунта                                                                                                                  |
| Аналитика аккаунта                   | детали аккаунта, Статистика                                                                                                                                  | из Статистики приходит её период, из деталей «Этот месяц»; смена периода здесь не меняет Статистику; «Все» → пресет                                                           |
| Новая транзакция                     | FAB, Главная, детали аккаунта                                                                                                                                | `kind` расход, доход, перевод; `sourceAccountId`; создание категории возвращает её в форму                                                                                    |
| Правка транзакции / перевода         | любой список                                                                                                                                                 | `kind = TRANSFER` для перевода; «Дублировать» заменяет экран; «Повторяющийся». После режима просмотра открывается шторкой поверх исходного экрана, см. отдельную спецификацию |
| Статистика (корень)                  | вкладка                                                                                                                                                      | все вкладки, фильтры, переходы в пресеты                                                                                                                                      |
| Статистика (пресет)                  | Теги → «Анализ»                                                                                                                                              | вкладка «Теги» и тег подставлены, есть «Назад», свой период: смена не трогает вкладку Статистика                                                                              |
| Категории, новая, правка             | «Ещё»                                                                                                                                                        | `type`, `parentId`; правка                                                                                                                                                    |
| Теги                                 | «Ещё»                                                                                                                                                        | «Показать транзакции», «Анализ»                                                                                                                                               |
| Повторяющиеся, новый, детали, правка | «Ещё», Главная                                                                                                                                               | создание категории из формы; переход к транзакции из истории                                                                                                                  |
| Настройки, Данные, CSV               | «Ещё»                                                                                                                                                        | CSV с пустым и с заданным фильтром; восстановление перезапускает приложение и показывает снекбар итога                                                                        |

**Отдельно:**

- поворот экрана и `adb shell am kill com.yehor.finora` (приложение в фоне) на подэкране
  не-стартовой вкладки: история и подсветка вернулись (Review Focus 5);
- предиктивный «Назад» жестом: тот же cross-fade, с корня Главной выход;
- быстрый двойной тап по строке списка открывает один экран;
- запись с Главной видна на сохранённой вкладке Транзакций без ручного обновления (Review Focus 2);
- пресет при сохранённых фильтрах вкладки Транзакции: в пресете фильтр пресета, на вкладке
  прежние фильтры (Review Focus 4);
- FAB: speed dial, скрытие при прокрутке, снекбар над FAB, как сейчас.

## 11. Риски

| Риск                                                                          | Что делаем                                                                    |
|-------------------------------------------------------------------------------|-------------------------------------------------------------------------------|
| Сломается аргумент на одном из экранов                                        | Шаг 1 отдельно на Nav 2, тест сериализации ключей, ручной прогон таблицы 10.1 |
| Падение на повторяющихся ключах                                               | Раздел 5.4 и два инструментальных теста                                       |
| ViewModel скрытой вкладки очищается (или наоборот, не очищается после снятия) | Декораторы на каждую историю (5.5), инструментальный тест                     |
| Анимация отличается                                                           | Явные одинаковые specs, сверка с `NavHost` 2.10.2, ручная проверка жеста      |
| Событие повторного тапа теряется                                              | `Channel.CONFLATED`, юнит-тест                                                |
| В 1.2.2 нет `ResultEventBus`                                                  | Копия из рецепта (5.7)                                                        |
| Paging 3.5 меняет поведение                                                   | Отдельный коммит в шаге 0, откатывается независимо                            |
| Какой-то экран всё ещё читает общий период                                    | `PeriodSelection` удаляется целиком, компилятор найдёт все места              |

## 12. Что оставлено исполнителю

- Точное API построения `ScopedKey` / `contentKey` в 1.2.2 (требование и тесты заданы, 5.4).
- Где именно хранится канал событий повторного тапа (в `FinoraNavigator` или рядом), если
  соблюдено CONFLATED и тестируемость на JVM.
- Имена файлов внутри `entries/` и как сгруппировать записи, если правило «один раздел, одно
  расширение `EntryProviderScope`» соблюдено.
- Порядок переноса ViewModel внутри шага 1.
