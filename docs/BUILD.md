# Сборка APK

## 1. Окружение

| Компонент | Версия |
|---|---|
| JDK | 17 (Temurin 17 или любой JDK 17) |
| Android SDK Platform | 35 (Android 15) |
| Android SDK Build-Tools | 35.0.0 |
| Gradle | 8.11.1 (поставляется wrapper'ом) |
| Android Gradle Plugin | 8.7.3 |
| Kotlin | 2.0.21 |

Проверка JDK:

```bash
java -version
```

Указать путь к SDK — в `local.properties` (файл не попадает в репозиторий):

```properties
sdk.dir=C:/path/to/Android/sdk
```

Или через переменную окружения `ANDROID_HOME`.

---

## 2. Команды

```bash
./gradlew assembleDebug        # отладочный APK → app/build/outputs/apk/debug/
./gradlew assembleRelease      # релизный APK → app/build/outputs/apk/release/
./gradlew test                 # модульные тесты (JVM)
./gradlew connectedAndroidTest # инструментальные тесты (нужно устройство или эмулятор)
./gradlew lint                 # статический анализ
./gradlew clean                # очистка сборки
```

На Windows используйте `gradlew.bat` вместо `./gradlew`.

---

## 3. Подпись релизной сборки

Ключ подписи **не хранится в репозитории**. Создайте его один раз:

```bash
keytool -genkeypair -v \
  -keystore sk-release.jks \
  -alias sk-release \
  -keyalg RSA -keysize 4096 -validity 10950
```

Укажите параметры через `~/.gradle/gradle.properties` (вне репозитория):

```properties
SK_KEYSTORE_FILE=/absolute/path/to/sk-release.jks
SK_KEYSTORE_PASSWORD=…
SK_KEY_ALIAS=sk-release
SK_KEY_PASSWORD=…
```

После этого `assembleRelease` соберёт подписанный APK.
Если параметры не заданы, сборка пройдёт без подписи — APK будет непригоден для
установки на устройство (Android отклонит его), но подготовится к сборке.

### Проверка подписи

```bash
$ANDROID_HOME/build-tools/35.0.0/apksigner verify --print-certs app/build/outputs/apk/release/app-release.apk
```

### Контрольная сумма

```bash
sha256sum app/build/outputs/apk/release/app-release.apk
```

---

## 4. Что собирается

| Артефакт | Путь |
|---|---|
| Debug APK | `app/build/outputs/apk/debug/app-debug.apk` |
| Release APK | `app/build/outputs/apk/release/app-release.apk` |
| Схема базы | `app/schemas/com.sk.app.data.db.SkDatabase/1.json` |
| Отчёт тестов | `app/build/reports/tests/testDebugUnitTest/index.html` |

Релизная сборка включает R8 (минификация и обфускация) и shrinkResources.

---

## 5. Полезные команды диагностики

```bash
./gradlew assembleRelease --info        # подробный лог
./gradlew :app:kspDebugKotlin --rerun-tasks   # перезапуск KSP после правки сущностей
./gradlew dependencies                  # дерево зависимостей
```

---

## 6. Особенности сборки в этом окружении

Внешние зависимости (AGP, Kotlin, Compose, Room) загружаются из Google Maven и Maven Central —
для первой сборки нужен доступ в интернет. После загрузки сборка работает офлайн
(кеш Gradle в `~/.gradle`).

Коэффициенты пересчёта единиц, схема базы и правила ProGuard лежат в репозитории;
ключ подписи и пароли — нет.
