# BoardHack: подготовка релиза и подписи

Статус на этапе 1:

- Публичное название приложения: **BoardHack** (под этим именем оно показывается в Android).
- Планируемый публичный репозиторий сайта и APK-релизов: `boardhack-site`.
- Планируемый публичный репозиторий исходников Android-приложения: `boardhack`.
- Лицензия приложения: GNU GPL v3, полный текст — `LICENSE` в корне репозитория.
- Третьи стороны и ассеты: см. `NOTICE.md`.

## Release-подпись

Секреты подписи не хранятся в репозитории. Gradle читает путь к файлу
настроек из переменной окружения `BOARDHACK_SIGNING_PROPERTIES` или из ключа
`boardhackSigningProperties` в игнорируемом git файле `local.properties`.

Файл настроек должен содержать:

```properties
storeFile=/absolute/path/to/boardhack-release.keystore
storePassword=...
keyAlias=boardhack
keyPassword=...
```

На рабочей машине файл и keystore лежат вне репозитория, с правами доступа
`600`. Их нужно зашифрованно скопировать минимум в два места (менеджер
паролей и офлайн-носитель): без keystore и пароля нельзя выпустить обновление,
которое Android установит поверх уже установленной версии.

Проверка локальной настройки:

```bash
./gradlew :app:assembleRelease
./gradlew :app:exportReleaseApk
android_sdk/build-tools/34.0.0/apksigner verify --print-certs -v apk/app.apk
```

Задача `exportReleaseApk` отключена, пока не задана корректная локальная
конфигурация подписи. Перед каждой публичной версией `versionCode` должен
увеличиваться.
