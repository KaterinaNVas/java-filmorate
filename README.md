# Filmorate

Приложение на Java 21, Spring Boot и H2. Для запуска из корня проекта нужны JDK 21 и Maven.

```shell
mvn test
mvn spring-boot:run
```

Сервер слушает порт 8080. При запуске [schema.sql](src/main/resources/schema.sql) создаёт недостающие таблицы, а [data.sql](src/main/resources/data.sql) заполняет справочники. Рабочая БД хранится в файле `db/filmorate.mv.db`. Запускайте приложение из одной и той же папки. Прежний файл `db/java-filmorate.mv.db` автоматически не переносится.

## Связи в H2

```mermaid
erDiagram
    MPA_RATINGS o|--o{ FILMS : mpa_id
    FILMS ||--o{ FILM_GENRES : film_id
    GENRES ||--o{ FILM_GENRES : genre_id
    FILMS ||--o{ LIKES : film_id
    USERS ||--o{ LIKES : user_id
    USERS ||--o{ FRIENDSHIPS : requester_id
    USERS ||--o{ FRIENDSHIPS : addressee_id
```

Spring выбирает UserDbStorage и FilmDbStorage через @Qualifier. В тестах контроллеров остались хранилища в памяти. JdbcTemplate передаёт значения через параметры SQL, GeneratedKeyHolder получает ID созданной записи. Сохранение фильма и его жанров выполняется в одной транзакции.

## Запросы

| Метод и путь | Результат |
| --- | --- |
| GET /genres и /genres/{id} | Шесть жанров или один жанр |
| GET /mpa и /mpa/{id} | Пять рейтингов MPAA или один рейтинг |
| POST и PUT /films | Создание и полное обновление фильма |
| GET /films и /films/{id} | Список фильмов или один фильм |
| PUT и DELETE /films/{id}/like/{userId} | Добавление и удаление лайка |
| GET /films/popular?count=10 | Сначала фильмы с большим числом лайков, при равенстве по возрастанию ID |
| POST и PUT /users | Создание и обновление пользователя |
| GET /users и /users/{id} | Список пользователей или один пользователь |
| PUT и DELETE /users/{id}/friends/{friendId} | Добавление и удаление связи от id к friendId |
| GET /users/{id}/friends | Все исходящие связи пользователя |
| GET /users/{id}/friends/common/{otherId} | Пересечение двух списков друзей |

Пример тела POST /films

```json
{
  "name": "Путешествие",
  "description": "Друзья отправляются в поход",
  "releaseDate": "2021-05-01",
  "duration": 95,
  "mpa": {"id": 2},
  "genres": [{"id": 2}, {"id": 1}]
}
```

Для PUT добавьте поле id. Названия берутся из справочников. Жанры возвращаются без повторов по возрастанию ID. Пустой массив очищает жанры. Неизвестный ID жанра или рейтинга приводит к HTTP 404.

## Как подтвердить дружбу

После PUT /users/1/friends/2 пользователь 2 виден в списке пользователя 1. Встречный PUT /users/2/friends/1 делает дружбу взаимной. DELETE /users/1/friends/2 удаляет только первую связь. В friendships хранится одна строка на пару. Встречная заявка меняет PENDING на CONFIRMED. Представление friendship_status показывает подтверждённую связь с обеих сторон. После удаления остаётся встречная заявка PENDING. При первом запуске старые встречные записи объединяются автоматически.

```sql
SELECT requester_id, addressee_id, status FROM friendship_status;

SELECT f.id, f.name, COUNT(l.user_id) AS votes
FROM films f LEFT JOIN likes l ON l.film_id = f.id
GROUP BY f.id, f.name
ORDER BY votes DESC, f.id LIMIT 10;

SELECT g.id, g.name FROM genres g
JOIN film_genres fg ON fg.genre_id = g.id
WHERE fg.film_id = 1 ORDER BY g.id;
```

Подробнее о проверке проекта в [TESTING.md](TESTING.md).
