# AGENTS.md

## Обзор проекта

Мод для Minecraft (NeoForge 1.21.1) — `Auto Feed`. Добавляет в инвентарь отдельный слот для еды, из которого игрок автоматически питается при неполной шкале голода.

## Сборка и запуск

- Сборка: `./gradlew build` (Windows: `gradlew.bat build`)
- Клиент: `./gradlew runClient`
- Сервер: `./gradlew runServer`

## Правила работы с репозиторием

- Не изменять сгенерированные каталоги `.gradle/`, `build/`, `run/`.

## Карта файлов

### Корень проекта

- `build.gradle`, `settings.gradle`, `gradle.properties` — конфигурация Gradle, NeoGradle (`userdev`, Parchment 2024.11.17) и параметры мода.
- `gradlew`, `gradlew.bat`, `gradle/` — обёртка Gradle.
- `LICENSE` — лицензия MIT.
- `README.md` — описание проекта.

### Исходный код (`src/main/java/com/autofeed/`)

- `AutoFeed.java` — точка входа NeoForge (`MODID = "autofeed"`), регистрация attachment-типов, capability, сетевых пакетов и обработчиков событий.

#### Хранение данных (`capability/`)
- `capability/FoodSlotAttachment.java` — attachment на базе `ItemStackHandler` (1 слот) для хранения еды игрока с проверкой `getFoodProperties`.
- `capability/FoodSlotProvider.java` — регистрация `EntityCapability` (`FOOD_SLOT`) для доступа к слоту еды игрока.

#### Клиент (`client/`)
- `client/FoodSlotConfig.java` — клиентский JSON-конфиг позиции вкладки (`autofeed-client.json`: сторона `TOP`/`BOTTOM`/`LEFT`/`RIGHT` и смещение вдоль края).

#### События (`event/`)
- `event/FoodSlotEvents.java` — автоматическое поедание по таймеру (`PlayerTickEvent.Post`), копирование слота при смерти (`PlayerEvent.Clone`) и синхронизация при входе (`PlayerEvent.PlayerLoggedInEvent`).

#### Миксины (`mixin/`)
- `mixin/InventoryScreenMixin.java` — отрисовка слота еды, подсказок и обработка кликов/Shift+Click в экране инвентаря.
- `mixin/ContainerScreenMixin.java` — перехват Shift+Click по еде в `AbstractContainerScreen` для перемещения в слот еды.

#### Сеть (`network/`)
- `network/FoodSlotPacket.java` — пакет клиент → сервер для помещения и извлечения еды из слота (обычный клик и Shift+Click).
- `network/FoodSlotSyncPacket.java` — пакет сервер → клиент для синхронизации содержимого слота еды.

#### Утилиты (`util/`)
- `util/FoodFilter.java` — фильтр разрешённой еды (чёрный список опасной/сырой еды и проверка вредных эффектов `MobEffectCategory.HARMFUL`).

### Ресурсы (`src/main/resources/`)

- `src/main/resources/META-INF/neoforge.mods.toml` — метаданные мода NeoForge.
- `src/main/resources/META-INF/accesstransformer.cfg` — access transformer.
- `src/main/resources/autofeed.mixins.json` — конфигурация миксинов (только `client`).
- `src/main/resources/pack.mcmeta` — метаданные ресурс-пака.
- `src/main/resources/assets/autofeed/lang/en_us.json`, `ru_ru.json` — файлы локализации.
