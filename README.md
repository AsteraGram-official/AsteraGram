<p align="center">
  <img src="branding/asteragram-logo-purple.png" width="92" alt="Логотип AsteraGram">
</p>

# AsteraGram

AsteraGram — неофициальный клиент Telegram для Android. Он добавляет свои настройки оформления и поведения чатов, не меняя ваш аккаунт Telegram.

## Что можно настроить

- **Внешний вид.** Три темы AsteraGram с предпросмотром: фиолетовая **Violet**, хвойная **Pine** и светлая **Dawn**. Здесь же можно сменить шрифт интерфейса и форму аватарок на своём устройстве.
- **Список чатов.** Гирлянда под заголовком «Чаты» и снежная шапка на верхнем крае нижней панели. В архиве есть отдельные папки для чатов.
- **Режим призрака.** Можно не отправлять индикатор «печатает» и отключить автоматическую отметку о прочтении в обычных личных чатах. Кто видит ваше время посещения и статус «в сети», настраивается через приватность Telegram.
- **Плагины.** Доступны в версии **Full**. Если плагины не нужны, выбирайте **Lite**.

## Где взять APK

Откройте [GitHub Actions](https://github.com/AsteraGram-official/AsteraGram/actions), выберите завершённую успешную сборку **AsteraGram Android Release** и скачайте архив `asteragram-release-apks` из раздела **Artifacts**. Внутри находятся APK вариантов **Full** и **Lite**.

Идентификатор приложения: `com.asteragram.messenger`.

## Исходники и переводы

- [Сценарий сборки](./.github/workflows/android-release.yml) содержит актуальные версии инструментов и команду сборки Full и Lite. Для своей сборки понадобятся собственные учётные данные Telegram API и ключ подписи. Не добавляйте их в репозиторий.
- Строки AsteraGram переводятся в [проекте Crowdin](https://crowdin.com/project/asteragram). В APK попадают переводы, сохранённые в репозитории на момент сборки.

## Лицензия и благодарности

AsteraGram распространяется по [GNU GPL v3 или более поздней версии](LICENSE). У сторонних компонентов сохраняются собственные лицензии и уведомления об авторстве.

Спасибо командам [Telegram for Android](https://github.com/DrKLO/Telegram), [Catogram](https://github.com/Catogram/Catogram), [Nekogram](https://gitlab.com/Nekogram/Nekogram) и [OwlGram](https://github.com/OwlGramDev/OwlGram).

Based on ExteraGram
