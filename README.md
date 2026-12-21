# Сервис друзей и реферальных приглашений

Автономный бэкенд-сервис для регистрации пользователей по реферальным приглашениям и управления дружескими связями. 


## Состав команды

* Кулачкова Анастасия - тимлид, настройка БД, реализация регистрации и получения реферального кода
* Вартик Дмитрий - реализация заявок в друзья
* Цылев Артем - реализация получения и удаления друзей
* Монич Никита - проверка заголовка X-User-Id, валидация данных запросов, интеграционные тесты
* Ланда Павел


[Распределение](https://docs.google.com/spreadsheets/d/1gtHK4xr47vY9gaSS17x1s2NeU_doWjehoUlSawM6bQ4/edit?usp=sharing)

[Отчет](https://docs.google.com/document/d/1Jz7UdlOV9IIhgAkO1CaC2yAHVWmrDHq9/edit?usp=sharing&ouid=114353800064176093995&rtpof=true&sd=true)


## Основные операции сервиса

| Операция | Входные данные | Ожидаемый результат |
| :--- | :--- | :--- |
| Создать пользователя без приглашения | Уникальный логин | Создан пользователь, возвращены его ID и реферальный код |
| Получить реферальный код | ID текущего пользователя | Возвращён его постоянный код |
| Зарегистрироваться по приглашению | Новый логин и действительный реферальный код | Создан пользователь, возвращены его ID, персональный код и ID пригласившего |
| Зафиксировать приглашение | Данные пригласившего и приглашённого | При регистрации по коду автоматически сохраняется одна реферальная связь |
| Отправить заявку в друзья | ID получателя | Создана заявка со статусом pending, возвращён её ID |
| Получить входящие заявки | ID текущего пользователя | Возвращены его входящие заявки, ожидающие решения |
| Принять заявку | ID открытой заявки | Статус accepted, создана двусторонняя дружеская связь |
| Отклонить заявку | ID открытой заявки | Статус rejected, дружеская связь не создаётся |
| Получить список друзей | ID текущего пользователя | Возвращены ID и логины друзей |
| Получить исходящие заявки | ID текущего пользователя | Возвращены ID заявок, получатели и статусы |
| Получить список приглашённых | ID текущего пользователя | Возвращены ID, логины и общее количество приглашённых |
| Отменить отправленную заявку | ID открытой заявки | Статус cancelled, после отмены можно отправить новую заявку |
| Удалить из друзей | ID друга | Дружеская связь удалена у обоих пользователей |

## Технологии и инструменты
### Backend

* Java 17 — язык программирования
* PostgreSQL — база данных
* JDBI (SqlObject, PostgresPlugin), HikariCP - доступ данных
* Jackson - сериализация
* JUnit 5 - тестирование
* Docker/Docker Compose - контейнеризация

## Инструкция по запуску

Убедиться, что докер запущен локально и у него есть возможность скачивать образы.

```
docker compose up --build -d

```

### Запуск автотестов

```
mvn clean test
```

### Сброс базы данных к стартовому состоянию

```
docker compose down -v && docker compose up --build -d
```



## Описание REST API

* Для всех операций от имени пользователя передаётся HTTP-заголовок:
  ```http
  X-User-Id: <UUID_пользователя>
  ```

  Передайте один заголовок с полным UUID существующего пользователя, например `X-User-Id: 00000000-0000-0000-0000-000000000001`.
  Отсутствующий, пустой, повторный или некорректный заголовок, а также неизвестный ID дают `401`.
  Если пользователь найден, но действие ему запрещено, сервис возвращает `403`.
  В учебном прототипе заголовок только имитирует вход. Для `POST /register`, `POST /join` и `GET /health` он не требуется.

* Все ошибки возвращаются в едином JSON-формате с соответствующим HTTP-статусом (400, 401, 403, 404, 409):
  ```json
  {
    "error": "Описание ошибки"
  }
  ```

| Операция | Метод и путь | Заголовки / Тело запроса | Пример успешного ответа (200) |
| :--- | :--- | :--- | :--- |
| Проверка работы сервера | `GET /health` | — | `{"status": "UP"}` |
| Регистрация без кода | `POST /register` | `{"login": "user6"}` | `{"id": "...", "login": "user6", "referralCode": "A1B2C3D4"}` |
| Регистрация по коду (ручной ввод) | `POST /join` | `{"login": "user6", "code": "DEMO0001"}` | `{"id": "...", "login": "user6", "referralCode": "...", "invitedBy": "00000000-...-0001"}` |
| Регистрация по ссылке | `POST /join?ref=DEMO0001` | `{"login": "user6"}` | `{"id": "...", "login": "user6", "referralCode": "A1B2C3D4", "invitedBy": "00000000-...-0001"}` |
| Получить свой реферальный код | `GET /code` | `X-User-Id: <UUID>` | `{"referralCode": "DEMO0001"}` |
| Список приглашённых | `GET /referrals` | `X-User-Id: <UUID>` | `{"invited": [{"id": "...", "login": "user6"}], "totalCount": 1}` |
| Отправить заявку в друзья | `POST /friend-requests` | `X-User-Id: <UUID>`<br>`{"receiverId": "<UUID>"}` | `200`: `{"id": "...", "senderId": "...", "receiverId": "...", "status": "pending"}` |
| Входящие заявки (`pending`) | `GET /friend-requests/incoming` | `X-User-Id: <UUID>` | `200`: `{"requests": [{"id": "...", "senderId": "...", "receiverId": "...", "status": "pending"}]}` |
| Исходящие заявки | `GET /friend-requests/outgoing` | `X-User-Id: <UUID>` | `200`: `{"requests": [{"id": "...", "senderId": "...", "receiverId": "...", "status": "pending"}]}` |
| Принять заявку | `POST /friend-requests/{id}/accept` | `X-User-Id: <UUID>` | `200`: `{"id": "...", "senderId": "...", "receiverId": "...", "status": "accepted"}` |
| Отклонить заявку | `POST /friend-requests/{id}/reject` | `X-User-Id: <UUID>` | `200`: `{"id": "...", "senderId": "...", "receiverId": "...", "status": "rejected"}` |
| Отменить исходящую заявку | `POST /friend-requests/{id}/cancel` | `X-User-Id: <UUID>` | `200`: `{"id": "...", "senderId": "...", "receiverId": "...", "status": "cancelled"}` |
| Список друзей | `GET /friends` | `X-User-Id: <UUID>` | `200`: `[{"id": "...", "login": "user2"}]` |
| Удалить из друзей | `DELETE /friends/{friendId}` | `X-User-Id: <UUID>` | `204 No Content` |

---

## Валидация запросов

При ошибке входных данных сервис возвращает `400` и JSON с полем `error`. Проверки выполняются до изменения данных.

* Для `POST /register`, `POST /join` и `POST /friend-requests` нужен один JSON-объект без повторяющихся и неизвестных полей. Значения `login`, `code` и `receiverId` передаются строками.
* Логин после удаления пробелов по краям должен содержать от 3 до 50 символов. Допустимы латинские буквы, цифры, точка, дефис и подчёркивание.
* Для `/join` нужен код из восьми заглавных латинских букв или цифр. Можно передать `code` в теле или `ref` в URL. Если указаны оба, они должны совпадать. Параметр `ref` нельзя повторять.
* Для `receiverId` и идентификаторов в пути нужен полный UUID в формате `8-4-4-4-12`. Например, `00000000-0000-0000-0000-000000000001`.

Для запуска проверок с временной PostgreSQL запустите Docker и выполните `mvn -Dtest=RequestValidationTest test`.

## Примеры проверки через `curl`

1. Получить реферальный код U1
```bash {"shell":"bash"}
curl -i http://localhost:8080/code \
  -H "X-User-Id: 00000000-0000-0000-0000-000000000001"
```
2. Зарегистрировать user6 по коду U1
```bash
curl -i -X POST http://localhost:8080/join \
  -H "Content-Type: application/json" \
  -d '{"login": "user6", "code": "DEMO0001"}'
```
3. Проверить список приглашённых у U1
```bash
curl -i http://localhost:8080/referrals \
  -H "X-User-Id: 00000000-0000-0000-0000-000000000001"
```
4. U2 отправляет заявку в друзья U3
```bash
curl -i  -X POST http://localhost:8080/friend-requests \
  -H "Content-Type: application/json" \
  -H "X-User-Id: 00000000-0000-0000-0000-000000000002" \
  -d '{"receiverId": "00000000-0000-0000-0000-000000000003"}'
```
5. U3 просматривает входящие заявки
```bash
curl -i  http://localhost:8080/friend-requests/incoming \
  -H "X-User-Id: 00000000-0000-0000-0000-000000000003"
```
6. U3 принимает заявку (подставьте ID заявки из шага 4)
```bash
curl -i  -X POST http://localhost:8080/friend-requests/<REQUEST_ID>/accept \
  -H "X-User-Id: 00000000-0000-0000-0000-000000000003"
```
7. U2 проверяет список друзей
```bash
curl -i  http://localhost:8080/friends \
  -H "X-User-Id: 00000000-0000-0000-0000-000000000002"
```
8. U2 удаляет U3 из друзей
```bash
curl -i  -X DELETE http://localhost:8080/friends/00000000-0000-0000-0000-000000000003 \
  -H "X-User-Id: 00000000-0000-0000-0000-000000000002"
```

### Пример запросов Postman

<details>
<summary>Показать примеры</summary>
  
<img width="1916" height="805" alt="image" src="https://github.com/user-attachments/assets/a42d7d4a-4274-42bd-ae72-0ee85af6159d" />


<img width="1919" height="913" alt="image" src="https://github.com/user-attachments/assets/c21aeb62-21b4-4872-9294-37d4f3859165" />


<img width="1917" height="859" alt="image" src="https://github.com/user-attachments/assets/9cf15565-6b02-4569-8b18-f4a2977c4ffd" />

<img width="1919" height="861" alt="image" src="https://github.com/user-attachments/assets/56f9343b-b1be-4735-97d9-c392a9a15280" />

<img width="1919" height="903" alt="image" src="https://github.com/user-attachments/assets/4f8396e0-54b2-4a22-b355-da868058b204" />

<img width="1919" height="882" alt="image" src="https://github.com/user-attachments/assets/90faf406-ce8f-4be0-8fa8-8f34772b0277" />

<img width="1919" height="841" alt="image" src="https://github.com/user-attachments/assets/c7155f7b-f5a6-4537-86a6-499b7ecf0795" />


<img width="1919" height="899" alt="image" src="https://github.com/user-attachments/assets/7c8bdc3a-5c3f-4887-be7f-078b2bf2d065" />

<img width="1919" height="887" alt="image" src="https://github.com/user-attachments/assets/ea698b92-7817-4c17-9a24-a6f94c631e8c" />


<img width="1919" height="844" alt="image" src="https://github.com/user-attachments/assets/651bb8aa-28ce-46b5-9357-ce91e14f08c9" />


<img width="1919" height="927" alt="image" src="https://github.com/user-attachments/assets/18fa895b-f669-46fc-9fca-1e1e51d62c2d" />

<img width="1919" height="913" alt="image" src="https://github.com/user-attachments/assets/b633e4e4-9d1f-4764-a68f-9c3e6642ace3" />


<img width="1919" height="860" alt="image" src="https://github.com/user-attachments/assets/c4bda398-2bfa-4c91-a81c-c114b67139a7" />


<img width="1919" height="909" alt="image" src="https://github.com/user-attachments/assets/2e9645d5-26c4-4200-9b39-f75235a066f8" />

<img width="1919" height="902" alt="image" src="https://github.com/user-attachments/assets/c3372258-f152-4ce8-93c9-e9187dc47d24" />

<img width="1919" height="798" alt="image" src="https://github.com/user-attachments/assets/83ea304b-57cd-488e-8700-bccc5dda5750" />



</details>

## Стартовые тестовые данные

При первом запуске базы данных автоматически создаются 5 тестовых пользователей без реферальных связей, открытых заявок и друзей:

| Обозначение в ТЗ | Логин | Реферальный код | UUID (`X-User-Id`) |
| :--- | :--- | :--- | :--- |
| **U1** | `user1` | `DEMO0001` | `00000000-0000-0000-0000-000000000001` |
| **U2** | `user2` | `DEMO0002` | `00000000-0000-0000-0000-000000000002` |
| **U3** | `user3` | `DEMO0003` | `00000000-0000-0000-0000-000000000003` |
| **U4** | `user4` | `DEMO0004` | `00000000-0000-0000-0000-000000000004` |
| **U5** | `user5` | `DEMO0005` | `00000000-0000-0000-0000-000000000005` |

---

## Результаты тестирования

Автотесты охватывают 13 основных и 3 дополнительных сценария. При запуске `mvn clean test` **прошли все 96 тестов** без ошибок и пропусков.

<img width="744" alt="Maven — 96 тестов пройдено, 0 сбоев, 0 ошибок, 0 пропусков" src="docs/test-results.png" />


## Архитектура проекта

Сервис построен по классической многослойной архитектуре (Layered Architecture) с ручным внедрением зависимостей (Dependency Injection) в точке сборки `App`. Такое разделение позволяет изолировать HTTP-транспорт и работу с БД от бизнес-логики и тестировать API как на реальной базе данных, так и на быстрых `InMemory`-хранилищах.

### Структура пакетов
```
src/main/java/org/friendship_referral_service/
├── config/          # Инициализация пула соединений HikariCP, JDBI и управление транзакциями
├── dao/             # Декларативные SQL-интерфейсы JDBI
├── dto/             # Модели запросов и ответов API
├── entity/          # Сущности
├── exception/       # Исключения
├── handler/         # HTTP-обработчики на базе com.sun.net.httpserver и единый BaseHttpHandler
├── service/         # Бизнес-логика, валидация правил ТЗ и управление границами транзакций
├── util/            # Вспомогательные утилиты (генератор 8-значных реферальных кодов)
├── App.java         # Composition Root: сборка всех зависимостей, роутинг и настройка пула потоков
└── Main.java        # Точка входа для запуска приложения
```

### Слои приложения и поток обработки запроса
1. Транспортный слой (`handler` + `dto`):
   * Принимает входящие HTTP-запросы через встроенный `HttpServer` с фиксированным пулом потоков.
   * Абстрактный `BaseHttpHandler` централизованно отвечает за сериализацию/десериализацию JSON (Jackson), аутентификацию пользователя по заголовку `X-User-Id` и перехват исключений с преобразованием в единый JSON-формат ошибок.
2. Сервисный слой (`service`):
   * Содержит всю бизнес-логику: проверку прав доступа (`403`), идемпотентность повторных запросов (`200` / `204`), защиту от дублей и встречных заявок (`409`).
   * Атомарные операции (регистрация по реферальному коду, принятие заявки с созданием двусторонней дружбы) оборачиваются в единую транзакцию через `TransactionRunner`.
3. Слой доступа к данным (`dao` + `entity`):
   * Реализован на JDBI (`SqlObject`) поверх пула соединений `HikariCP`.
   * Целостность данных дополнительно гарантируется на уровне схемы PostgreSQL (`referral_service`).

### Модель данных (PostgreSQL, схема `referral_service`)
* users — учётные записи пользователей (`id`, `login`, `referral_code`, `invited_by`, `created_at`). Поле `invited_by` ссылается на `users(id)` и фиксирует реферальную связь; при удалении из друзей это поле не очищается.
* friendship_request — заявки в друзья (`id`, `sender_id`, `receiver_id`, `status`, `created_at`, `updated_at`). Статус хранится в типе `ENUM` (`pending`, `accepted`, `rejected`, `cancelled`). Ограничения БД запрещают отправку заявки самому себе и дублирование открытых заявок между одной парой пользователей.
* friendship — подтверждённые дружеские связи (`id`, `user_id`, `friend_id`, `created_at`). При принятии заявки в одной транзакции создаются две симметричные записи (`U1 → U2` и `U2 → U1`), а при удалении из друзей удаляются обе.

### Модель данных (ER-диаграмма)

<img width="472" height="346" alt="image" src="https://github.com/user-attachments/assets/afdffb3a-4d59-41a9-8787-591b966c4a71" />
