<div align="right">

[English](README.md) · **Русский**

</div>

<div align="center">

# AI Edge Gallery • cxGenesis

**Модифицированная версия приложения Google AI Edge Gallery под названием *cxGenesis* с расширенными возможностями для локального запуска нейросетей на мобильных устройствах.**

[![Platform](https://img.shields.io/badge/Платформа-Android%2012%2B-3DDC84?style=flat&logo=android&logoColor=white)](#)
[![Release](https://img.shields.io/github/v/release/cxvimba/AI-Edge-Gallery-cxGenesis?label=Версия&color=blueviolet)](https://github.com/cxvimba/AI-Edge-Gallery-cxGenesis/releases)
[![License](https://img.shields.io/badge/Лицензия-Apache%202.0-blue.svg)](LICENSE)
[![Author](https://img.shields.io/badge/Автор%20мода-cxvimba-black?style=flat&logo=github)](https://github.com/cxvimba)

<a href="https://github.com/cxvimba/AI-Edge-Gallery-cxGenesis/releases">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="https://static.cd-mikusya.ru/downloads/git-logo/download-cxgenesis-dark.png">
    <img src="https://static.cd-mikusya.ru/downloads/git-logo/download-cxgenesis-light.png" alt="Download cxGenesis" width="290">
  </picture>
</a>

</div>


## Что нового в cxGenesis

### Производительность и ядро
* Максимальное окно контекста увеличено с 4K до **32 768** токенов.
* Поддержка аппаратного ускорения **GPU** включена по умолчанию.
* Расширена поддержка импорта сторонних моделей, добавлена встроенная модель без цензуры и исправлена загрузка `Gemma 3 1B`.

### Управление памятью и защита от зацикливаний
* Скрытые блоки мыслей (`<thought>`) автоматически вырезаются из истории перед отправкой в модель для экономии токенов.
* Настраиваемый диапазон последних сообщений для сохранения высокой скорости и стабильности на длинных диалогах.
* Перехватчик зацикливаний, предотвращающий зацикливание модели при ответе (Экспериментальное).

### Инструменты для работы с диалогами
* Редактирование, удаление и перегенерация сообщений.
* Переименование чатов вручную прямо в боковом меню.
* Удобная выгрузка диалогов в формате `.md` для отправки в заметки или мессенджеры.
* Отображение HUD: потребления ОЗУ, нагрузки на ЦП, заполнения контекста и скорости генерации (`ток/с`) в реальном времени.

### Фоновая работа и приватность
* Работа нейросети не прерывается и не сбрасывается при сворачивании приложения.
* Отображение статуса генерации в шторке уведомлений и тактильный виброотклик по завершении.
* Вырезана анонимная аналитика.

### Бэкап, поиск и кастомизация
* Поиск по всем диалогам и сообщениям внутри них через боковое меню.
* Экспорт и импорт всей базы диалогов вместе со всеми прикреплёнными медиа файлами.
* Кастомные обои чата с выбором из галереи и регулируемым затемнением.
* Встроенный инструмент в настройках для удаления временных файлов.

### Локализация
* Интерфейс, меню и подсказки полностью переведены на русский.


## Демонстрационные скриншоты

| Активный чат | Быстрые действия в боковом меню |
| :---: | :---: |
| <img width="576" height="1280" alt="image" src="https://github.com/user-attachments/assets/3936375e-3db2-402b-a109-1d8d98b1daf5" /> | <img width="576" height="1280" alt="image" src="https://github.com/user-attachments/assets/646dcd2f-45c7-49bb-95c3-35a74a48d9f1" /> |

| История диалогов | Настройка конфигурации модели | Обзор сторонней модели в меню выбора |
| :---: | :---: | :---: |
| <img width="576" height="1280" alt="image" src="https://github.com/user-attachments/assets/2fc733db-5143-4def-aa43-ac96f800e0dc" /> | <img width="576" height="1280" alt="image" src="https://github.com/user-attachments/assets/7c094db5-7b26-4d58-bc2d-7b726e97f0f5" /> | <img width="576" height="1280" alt="image" src="https://github.com/user-attachments/assets/b6ad9fc2-b29b-410b-bd74-4972b19c75a5" /> |


## Установка

1. Перейдите на страницу [**Releases**](https://github.com/cxvimba/AI-Edge-Gallery-cxGenesis/releases) и скачайте актуальный `.apk` файл.
2. Установите приложение на смартфон.


## Сборка из исходников

1. Клонируйте репозиторий:
   ```bash
   git clone https://github.com/cxvimba/AI-Edge-Gallery-cxGenesis.git
   ```
2. Откройте папку **`Android/src`** в **Android Studio**.
3. Дождитесь синхронизации Gradle и соберите проект через **Build => Generate Signed App Bundle or APK...**.


## Лицензия и благодарности

* Основано на открытом проекте [**google-ai-edge/gallery**](https://github.com/google-ai-edge/gallery) (Google LLC), распространяемом под лицензией **Apache License 2.0** (см. [LICENSE](LICENSE)).
* Автор модификации и доработок: [**cxvimba**](https://github.com/cxvimba).
