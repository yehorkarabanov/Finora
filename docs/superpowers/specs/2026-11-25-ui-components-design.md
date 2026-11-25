# UI-компоненты и миграция экранов на дизайн-систему: design

**Статус:** спека, кода нет. Спека A из четырёх (A: компоненты, B: даты и время, C: фильтры и
статистика, D: редакторы). Источник фактов: [design-system-audit.md](../../design-system-audit.md)
(инвентарь мест вызова, решения D1–D9). Правила: [ui-design-system.md](../../ui-design-system.md).
Пути ниже относительно `app/src/main/java/com/yehor/finora/`. Номера строк плывут.

## 1. Зачем

Экраны собраны наполовину из компонентов `designsystem/`, наполовину из голых M3-компонентов и
локальных копий (16 `AlertDialog`, 15 `HorizontalDivider`, ~9 самодельных бейджей, 6 видов пустых
состояний, 4 поля поиска). Из-за этого:

- одни и те же вещи выглядят по-разному (отступы, радиусы, цвета контейнера);
- часть UI-багов (#9, #10, #11: рипл больше пилюли) сидит в общих компонентах и повторяется;
- `ui-design-system.md` обещает то, чего тест не проверяет.

Цель этой спеки: после неё в `ui/` нет голых M3-компонентов из списка запретов, каждый повторяющийся
рецепт стал одним компонентом Finora, а `DesignSystemBoundaryTest` это охраняет.

## 2. Цели, не-цели, анти-цели

**Цели**

1. Исправлены существующие компоненты (раздел 4.1).
2. Новые компоненты из раздела 4.2 есть в `designsystem/component/…`, у каждого запись в
   `ComponentCatalog.kt` (light и dark).
3. Все места вызова из аудита (2.2, 2.3, 4) и найденные при сверке переведены на компоненты.
4. `DesignSystemBoundaryTest` запрещает в `ui/` импорты из раздела 6. Запрет добавляется в том же
   PR, где мигрированы последние места.
5. `ui-design-system.md` обновлён для каждого компонента в том же PR, где компонент появился.
6. Закрыты: #9, #10, #11, #20, #44, #45, #47, #49, #62, #67, #75 (иконка строки), #24 (часть
   «компоненты»; полностью после спек B–D).

**Не-цели**

- Изменения поведения фильтров и статистики (D4, #46, #55, #56, #60): спека C.
- Пикеры даты и времени (`DatePicker`, `TimePicker`): спека B. Их файлы в этой спеке не трогаем.
- Редакторы (#19, #31, #34, #36, #37): спека D.
- Свой текстовый ввод. `TextField` в `ui/` остаётся (кроме полей поиска, они становятся
  `SearchField`). `Scaffold` тоже остаётся.
- Скриншот-тесты. Их в проекте нет; проверка вида по превью каталога и на устройстве.

**Анти-цели** (провал, даже если «работает»)

- Новый цвет, не из `MaterialTheme.colorScheme` / `MaterialTheme.finance` / `finance.accent`.
- Иконка не из `AppIcons` или из другого набора/стиля. `AppIcons` построен на Material Icons
  Outlined (кроме активных иконок вкладок, они Filled). Новая иконка, если нужна, берётся из того же
  набора и стиля и добавляется свойством в `AppIcons`.
- Компонент с параметрами-«ручками» на каждый случай (флаги `compact`, `inCard`, `style = 1..5`).
  Если варианты расходятся по виду, это отдельные компоненты (решение пользователя 2026-11-25).
- Компонент без записи в каталоге или без превью light/dark.
- Анимация без запасного варианта для reduce-motion.
- Видимое изменение экрана, которое не вытекает из этой спеки (сдвиги вёрстки, другие отступы
  вне токенов).

## 3. Ограничения

- Цвета, типографика, формы: только токены из `theme/`. Мятная заливка только парой
  `primaryContainer` + `finance.onMint`. `primary`: текст, иконки, кольца, мягкий тинт 12%.
- Разделители и обводки: только `hairline(isDark)` (решение D2).
- Каждый публичный компонент: `modifier: Modifier = Modifier`, цвета только из темы, 48dp зона
  нажатия, `contentDescription` у иконочных кнопок, семантика (`heading()`, `Role.*`, `selected`).
- Строки в `values/strings.xml` и `values-ru/strings.xml`. В русском «тег», не «метка» (D9).
- `pressScale` и рипл рисуются на видимой фигуре, а не на 48dp зоне нажатия (раздел 4.1).
- Проверки каждого PR: `./gradlew :app:testDebugUnitTest` зелёный (включая
  `DesignSystemBoundaryTest`), превью каталога light/dark просмотрены, затронутые экраны проверены
  на устройстве в обеих темах.

## 4. Решения

### 4.1 Исправления существующих компонентов

| Компонент                                             | Что меняется                                                                                                                                                                                                                                                                                                                                                                             |
|-------------------------------------------------------|------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| `FilterPill`                                          | Внешняя 48dp коробка: `clickable(indication = null)`. Внутренняя пилюля: `pressScale` + `indication(ripple())` (как в `SegmentedPill`). Убрать обводку `primary @ 40%` у активного. Фиксированная видимая высота 32dp. Новые параметры `leadingIcon: ImageVector? = null`, `trailingIcon: ImageVector? = null`.                                                                          |
| `RoundIconButton`                                     | Рипл и `pressScale` на внутреннем 40dp круге.                                                                                                                                                                                                                                                                                                                                            |
| `SmallPill` (новый в `designsystem/component/input/`) | Переезжает из `ui/operations/EditFormComponents.kt`. `SmallPill(label, onClick, modifier, icon: ImageVector? = null)`: `surfaceContainerLow`, `AmountStyle` 14sp, 32dp видимая высота в 48dp зоне, рипл и `pressScale` внутри. 8 мест: `EditFormComponents` (2), `AccountEditScreen`, `DetailsAmountHeader`, `TransferDetails` (2), `TransferForm`, `RecurringEditScreen`. Закрывает #9. |
| `FinoraNavBar`                                        | Решение D6: под каждой неактивной иконкой подпись `labelSmall`; активная пилюля без изменений. Высота панели остаётся 56dp (иконка + подпись помещаются; моё решение), поэтому FAB, отступы контента и `FabScroll` не сдвигаются. Закрывает #44.                                                                                                                                         |
| `GroupedCard`                                         | Параметр `color: Color = surfaceContainer`. `RecurringCard` удаляется: 2 места с цветом по умолчанию → `GroupedCard`, 2 места с `errorContainer` → `StatusBanner` (4.2). Плюс форма сегмента (`sliceShape`, 4.2).                                                                                                                                                                        |
| `RoundIcon`                                           | Параметры `container: Color = tint.copy(alpha = 0.16f)`, `shape: Shape = CircleShape` (для плиток счетов 12dp скруглённый квадрат). Самодельные круги (~10) переходят на него.                                                                                                                                                                                                           |
| `AmountText`                                          | Без изменений. Суммы с `Text(AmountStyle)` переходят на `AmountText(..., animate = false)`: `RecurringScreen.kt` (~271), `RecurringDetailScreen.kt` (~323, ~374). Закрывает #20.                                                                                                                                                                                                         |
| `FinoraSheet`                                         | Код не меняется: M3 `ModalBottomSheet` не принимает свою анимацию. В доке §5 переписать: `FinoraMotion.sheet` только у шторки редактора; `FinoraSheet` использует движение M3.                                                                                                                                                                                                           |
| `PrimaryButton`                                       | Параметр `inverted: Boolean = false`: тёмная пилюля (`finance.onMint`) с мятным текстом, для кнопки на мятной карточке (пустое состояние «Счета»). Заменяет голый `Button` в `AccountComponents.kt`.                                                                                                                                                                                     |
| Отступы                                               | Новый `theme/Spacing.kt`: `FinoraSpacing.screen = 20.dp` (D8), `card = 16.dp`, `row = 14.dp`. Места с 18dp полей экрана переходят на `screen`.                                                                                                                                                                                                                                           |

### 4.2 Новые компоненты

Принцип: один вид = один компонент. Там, где сверка нашла разные виды, это разные компоненты, а
не флаги. Если в процессе найдётся ещё один вид, повторяющийся хотя бы в 2 местах, он тоже
становится компонентом (и попадает в каталог и доку).

**Диалоги и действия** (`component/dialog/`, `component/button/`)

- `FinoraDialogFrame(onDismiss, modifier, content)`: 28dp углы, `surfaceContainer`, hairline.
  Основа для всех диалогов. `RestoreDialogs` (сейчас `surfaceContainerHigh`) переходит на него.
- `FinoraAlert(title, onConfirm, onDismiss, confirmLabel, modifier, text: String? = null,
  dismissLabel: String? = stringResource(action_cancel), destructive = false,
  icon: ImageVector? = null, body: (@Composable () -> Unit)? = null)`.
  `dismissLabel = null` убирает вторую кнопку (диалог ошибки в `RecurringDetailScreen`). `body` для
  прокручиваемого содержимого (`DeleteCategoryDialog`). Кнопки внизу справа: `TextAction`; у
  `destructive` подтверждение в цвете `error`. Решение D1: диалоги для любого подтверждения.
  Заменяет 16 `AlertDialog` (список в аудите C1) и частный `RecurringAlert`. `onDismiss`
  вызывается и кнопкой отмены, и нажатием мимо, и «назад». Если найдётся диалог, где эти пути
  должны различаться, добавляется необязательный `onCancel`. Диалог, который не ложится на
  `title` + `text`/`body` + до двух действий (поле ввода в `body` ложится), строится прямо на
  `FinoraDialogFrame`.
- Диалог «Возобновить» в `RecurringDetailScreen` (3 действия столбиком) строится на
  `FinoraDialogFrame` + `DialogActionsColumn(actions)`, где действия: `PrimaryButton`,
  `SecondaryButton`, `TextAction`. `DialogActionsColumn` выносится в компонент, только если
  найдётся второй такой диалог; иначе остаётся в фиче.
- `TextAction(label, onClick, modifier, destructive = false, enabled = true)`: текстовая кнопка
  в форме пилюли, текст `primary` (или `error`). Заменяет все `TextButton` в `ui/`: 14 вне диалогов
  (аудит C14) и ~40 в диалогах.
- `SecondaryButton(label, onClick, modifier, enabled = true)`: пилюля с обводкой `hairline()`,
  текст `onSurface`. Заменяет `OutlinedButton` (2 места).
- `SoftButton(label, onClick, modifier, icon: ImageVector? = null)`: мягкий тинт (`primary` на
  `primary @ 12%`), пилюля, 48dp зона, рипл внутри. Для «Восстановить» (`AccountsScreen`),
  «Возобновить» (`RecurringUi`) и похожих действий-чипов, которые в доке описаны как soft-chip.

**Разделители** (`component/list/`)

- `FinoraDivider(modifier, start: Dp = 0.dp, end: Dp = 0.dp)`: 1px `hairline()`. Отступы в
  проекте: нет, 14/14, 16/16, 14/0, 62/14. Заменяет все `HorizontalDivider` (15), `ShelfDivider`
  (20+ мест), `SettingsDivider`, оба `RowDivider`.
- `FinoraVerticalDivider(modifier, height: Dp)`: вертикальный hairline. Заменяет `FigureDivider`
  (`StatisticsTags`) и `SummaryDivider` (`TransactionsList`).

**Бейджи** (`component/display/`)

- `FinoraBadge(text, modifier, icon: ImageVector? = null)`: только для чтения, нейтральный
  (`onSurfaceVariant` на `surfaceContainerHighest`), пилюля, один размер (паддинги и стиль выбирает
  исполнитель, один набор на все). Места: `AccountPill`, `PickerBadge`, `SettingsBadge`,
  `RecurringPill`, `TagChip` в `TransactionRow`.
- `TintedBadge(text, color, modifier, icon: ImageVector? = null)`: фон `color` с прозрачностью
  мягкого тинта, текст через `textAccent(color, base, tintAlpha)`. Места: бейдж категории
  (`CategoryComponents`), `PercentBadge` (`AnalyticsSections`).
- `TagChip` с `onRemove` (`ui/common/TagComponents.kt`) остаётся в фиче, но рисуется на
  `TintedBadge`/`FinoraBadge` + `RoundIconButton`. Конфликт имён с `TransactionRow.TagChip`
  исчезает.
- `BackedUpChip` (`RestoreDialogs`, полноширинная плашка) не бейдж: он становится `StatusBanner`.

**Строки и списки** (`component/list/`)

- `SelectableRow(title, selected, onClick, modifier, control: RowControl = RowControl.Check,
  controlAtStart: Boolean = false, icon: (@Composable () -> Unit)? = null, subtitle: String? = null,
  enabled: Boolean = true, disabledReason: String? = null)`. `RowControl`: `Check`, `Radio`,
  `TriState(state)`, `None` (только галочка-иконка при выборе). Построен на `ListRow`. Семантика
  `selected` и `Role.Checkbox` / `Role.RadioButton`. Заменяет 10 `Checkbox`, 1 `TriStateCheckbox`,
  4 `RadioButton`, 5 `ListItem`. Строки выбора всегда внутри `GroupedCard` (разные поверхности
  `surfaceContainerHigh` уходят).
- Недоступная строка (моё решение после проверки исполнителем): два состояния, не одно.
    - `enabled = false`: опция сейчас невозможна (сортировка, #45; фильтр суммы, #46). Название и
      контрол тускнеют до 38%.
    - `locked = true`: значение задано чем-то другим (дочерняя категория, покрытая родителем).
      Название в полном контрасте, контрол показывает `selected`, но тусклый.
    - В обоих случаях нажатие не меняет значение, а раскрывает под строкой `disabledReason`
      (анимация высоты из `FinoraMotion`, reduce-motion: мгновенно). Подсказка остаётся, пока
      открыта шторка. Без снекбара. Для TalkBack строка остаётся нажимаемой, причина в
      `stateDescription`. Закрывает #45.
- Дерево категорий в `CategoryFilterSheet` (отступ по глубине, состояние «покрыто родителем»,
  `ScopePill`, кнопка раскрытия) остаётся компонентом фичи `CategoryTreeRow`, но собирается из
  `SelectableRow` + `RoundIconButton`. Дочерние строки в полном контрасте, отступ и линия-отвод
  слева (закрывает #49). «Покрыто родителем» = `selected = true`, `locked = true`,
  `disabledReason` объясняет. `UncategorizedRow` туда же.
- `SwitchRow(title, checked, onCheckedChange, modifier, subtitle: String? = null)`. Заменяет
  `Switch` (2 места).
- `ActionTile(icon, label, onClick, modifier)`: плитка действия. Заменяет `OrganizeTile`
  (`MoreSheet`) и плитки `RecurringDetailScreen`. Один радиус из `FinoraShapes` (выбирает
  исполнитель; сейчас 18dp и другой).
- `GroupedCard` сегменты: `sliceShape(index, count)` (внешние углы 22dp, внутренние 4dp) рядом с
  `GroupedCard`. Решение D7. Заменяет 3 копии (`CategoryComponents`, `FilterSheetComponents`,
  `TransactionsList`).

**Пустые состояния** (`component/display/`)

- `EmptyState(icon, title, body, modifier, actionLabel: String? = null, onAction: (() -> Unit)? =
  null)`: на всю область, по центру, `RoundIcon` 64dp (`primary`), `PrimaryButton`. Места:
  `TransactionsList` (включая варианты «по фильтру»), `CategoriesScreens`, `RecurringScreen`,
  `TagsScreen` (пустой список).
- `EmptyCard(text, modifier, icon: ImageVector? = null, actionLabel: String? = null, onAction:
  (() -> Unit)? = null)`: компактная карточка внутри секции или шторки. Места: `DashboardScreen`
  (строка в `GroupedCard` и `EmptyLine`), `TagsScreen.NoResults`, раздел «Теги» в экспорте CSV.
- Пустое состояние «Счета» (мятная карточка) единственное такое: остаётся в фиче, кнопка
  `PrimaryButton(inverted = true)`.
- Конфликт имён `TransactionsList.EmptyState` уходит.

**Баннеры** (`component/display/`)

- `StatusBanner(text, modifier, tone: BannerTone = Neutral, icon: ImageVector? = null,
  action: (@Composable () -> Unit)? = null)`. Тонов два: `Neutral` (`secondaryContainer`) и
  `Error` (`errorContainer`). Тона `Warning` нет: в токенах нет цвета предупреждения (решено
  2026-11-25). `action` принимает `TextAction` или `PrimaryButton`. Места: `AccountDetailScreen`
  (архивный счёт), `AccountAnalyticsScreen` (`Card`), `RecurringScreen`, `RecurringDetailScreen`,
  `BackedUpChip`.

**Шторки** (`component/sheet/`)

- `SheetHeader(title, modifier, trailing: (@Composable () -> Unit)? = null)`: `titleLarge`,
  `heading()`. Слот справа всегда занимает 48dp по высоте, есть в нём кнопка или нет, поэтому
  шторка не прыгает при появлении «Очистить» (причина #47 по сверке: высота кнопки в заголовке).
  Заменяет `FilterSheetHeader`, `SheetTitle`, заголовки в `SettingsScreen` (сейчас `titleMedium`),
  `TagsScreen`, `AnalyticsComponents` («Готово»).
- `SearchField(query, onQueryChange, placeholder, modifier, onSearch: () -> Unit = clearFocus)`:
  пилюля, `surfaceContainer`, hairline, иконка поиска, `ImeAction.Search`, кнопка очистки
  `RoundIconButton` с одной строкой описания. Один вид на все 9 мест (`TransactionsFilters`,
  `FilterSearchField` и его 5 вызывающих, `TagsScreen`, `SettingsScreen`). Закрывает #62.
- `CurrencyPickerSheet(selected, onSelect, onDismiss)`: `FinoraSheet` + `SheetHeader` +
  `SearchField` + `SelectableRow(Radio)`. Места: `SettingsScreen`, `AccountEditScreen`. Секцию
  «часто используемые» (#70) не делаем, но компонент оставляет под неё место.
- `PeriodSelector` и `AccountSelector` (`AnalyticsComponents`) переходят с голого
  `ModalBottomSheet` на `FinoraSheet` + `SheetHeader` + `SelectableRow`. Строка «Все счета» получает
  `RoundIcon(AppIcons.Account)` вместо пустой коробки (#75). Смысл «все счета» не меняется: это
  спека C.

**Навигация** (`component/navigation/`)

- `TopBar(title, onBack, modifier, actions: @Composable RowScope.() -> Unit = {})`: выносится
  `ui/common/OrganizeTopBar.kt` в дизайн-систему. Заменяет `TopAppBar` + `IconButton`
  (`AccountDetailScreen`, `AccountAnalyticsScreen`).

### 4.3 Остальная зачистка

Списки мест в аудите, разделы 2.3 и 4 («Other leftovers»), плюс найденное при сверке:

- `IconButton` → `RoundIconButton`: 13 мест, включая 3 кнопки очистки поиска (уходят с
  `SearchField`) и переключатель периода в `AnalyticsComponents`.
- `RoundedCornerShape(50)` / `CircleShape` на пилюлях → `PillShape`.
- Самодельные карточки → `GroupedCard`; самодельные заголовки секций → `SectionHeader`
  (`DayHeader` остаётся, если меньше намеренно: решает исполнитель по виду).
- Дубли имён: `AnalyticsComponents.AmountText` → `CellAmount`; `EditFormComponents.AccountPill` →
  `AccountSelectorPill`.
- Движение: спецификации редактора (`EditorShelf`, `EditOverlay`) переезжают в `FinoraMotion`;
  разовые `tween`/`spring` из аудита заменяются на `FinoraMotion`.
- Нажатие: все `clickable` из аудита 2.3 либо переходят на компонент, либо получают `pressScale`.
- Иконка сортировки (#77) → спека C (меняется вместе с чипами фильтров).

## 5. Подходы

1. **Компонент за компонентом, миграция сразу (выбрано).** Каждый PR вводит группу компонентов,
   переводит все их места и добавляет запрет в тест. В конце PR в `ui/` не остаётся старого
   рецепта. Медленнее на старте, но тест сразу охраняет результат.
2. Сначала все компоненты, потом миграция по экранам. Быстрее видно каталог, но месяцами живут
   два способа, и запреты в тест нельзя добавить до конца.
3. Тонкие обёртки над M3 без изменения вида. Дешево, но не закрывает разнобой вида, ради
   которого всё затевается.

## 6. `DesignSystemBoundaryTest`

Новый тест: ни один файл в `ui/` не импортирует `androidx.compose.material3.<Имя>` из списка
запретов. Проверка по строкам `import`, не по вызовам (точнее и дешевле). `designsystem/` в
разрешённом списке. Плюс тест: в `ui/` нет импортов `androidx.compose.material.icons` (сейчас
нарушений нет, тест фиксирует правило из доки §3).

Список растёт по PR:

| PR | Добавляет в запреты                                                                 |
|----|-------------------------------------------------------------------------------------|
| A1 | — (только исправления)                                                              |
| A2 | `AlertDialog`, `TextButton`, `OutlinedButton`, `Button`                             |
| A3 | `HorizontalDivider`, `VerticalDivider`, `Card`, `TopAppBar`, `IconButton`, `Switch` |
| A4 | `ListItem`, `ModalBottomSheet`, `Checkbox`, `TriStateCheckbox`, `RadioButton`       |

`DatePicker`, `DateRangePicker`, `TimePicker` добавляет спека B.

## 7. Порядок работы (PR)

1. **A1. Основа.** Раздел 4.1 целиком, `FinoraSpacing`. Закрывает #9, #10, #11, #20, #44.
2. **A2. Диалоги и действия.** `FinoraDialogFrame`, `FinoraAlert`, `TextAction`,
   `SecondaryButton`, `SoftButton`. Все 16 диалогов и все `TextButton`.
3. **A3. Отображение.** `FinoraDivider`, `FinoraVerticalDivider`, `FinoraBadge`, `TintedBadge`,
   `StatusBanner`, `ActionTile`, `SwitchRow`, `TopBar`, `IconButton` → `RoundIconButton`.
4. **A4. Списки и шторки.** `SelectableRow`, `CategoryTreeRow`, `SheetHeader`, `SearchField`,
   `EmptyState`, `EmptyCard`, `sliceShape`, `CurrencyPickerSheet`, переезд селекторов на
   `FinoraSheet`. Закрывает #45, #47 (проверить на устройстве), #49, #62, #67, #75.
5. **A5. Зачистка.** Раздел 4.3, записи каталога для `FinoraSheet`, `RangeWheelsSheet`,
   `DonutChart`, `TrendBars`, `BalanceLine`, остальные правки доки из аудита §4.

Между PR старые и новые способы живут рядом; запрет в тесте касается только того, что уже
мигрировано (так и задумано). Каждый PR: реализация, ревью по этой спеке и `ui-design-system.md`,
тесты зелёные, превью
light/dark просмотрены, `ui-design-system.md` обновлён для своих компонентов.

## 8. Изменения в `ui-design-system.md`

В том же PR, что и код:

- §2 карта пакетов: новые файлы (`dialog/`, `Spacing.kt`, компоненты из 4.2).
- §3: `FinoraSpacing` вместо «18-20dp». Ветка динамического цвета в `Theme.kt` удаляется вместе с
  параметром `dynamicColor` (никто не передаёт `true`; проверить grep'ом перед удалением), и
  тогда «fixed Obsidian schemes» в доке станет правдой.
- §4: строки для каждого нового компонента; `FilterPill`, `RoundIcon`, `GroupedCard`,
  `PrimaryButton`, `FinoraNavBar` с новыми параметрами.
- §4 `FinoraSheet`: «диалоги только для разрушительных действий» → «диалоги для подтверждений
  (`FinoraAlert`), выбор в шторках» (D1).
- §2: «enforced by `DesignSystemBoundaryTest`» дополнить списком запретов.
- §5 и §7: исправить формулировки про `FinoraMotion.sheet`, live region и превью (аудит §4).

## 9. Оставлено исполнителю

- Точные паддинги и стиль текста `FinoraBadge` (один набор), радиус `ActionTile`.
- Внутреннее устройство компонентов, имена приватных частей, порядок мест внутри PR.
- Нужен ли `DialogActionsColumn` как компонент (правило: да, если мест 2+).
- Если при миграции найдётся вариант, который не ложится ни на один компонент: повторяется в 2+
  местах → новый компонент (с каталогом и доком); одно место → собрать из существующих
  компонентов в фиче.
