# Filmorate

Filmorate хранит фильмы и пользователей, позволяет ставить лайки и находить общих друзей. Ниже описана схема хранения данных в PostgreSQL для взаимопроверки. Приложение на этой ветке работает с хранилищами в памяти. Файл [schema.sql](docs/schema.sql) создаёт таблицы и заполняет справочники.

## ER-диаграмма

![ER-диаграмма базы Filmorate](docs/filmorate-erd.png)

| Таблицы | Как устроена связь |
| --- | --- |
| `films` → `mpa_ratings` | У фильма может быть один рейтинг MPA. Один рейтинг используется во многих фильмах. `mpa_code` допускает `NULL` для фильмов, добавленных без рейтинга. |
| `films` ↔ `genres` | Один фильм может иметь несколько жанров, а один жанр может встречаться у многих фильмов. Каждая пара хранится отдельной строкой в `film_genres`. |
| `films` ↔ `users` | Каждый лайк хранится отдельной строкой. Ключ `(film_id, user_id)` гарантирует один лайк пользователя на фильм. |
| `users` ↔ `users` | `requester_id` хранит автора заявки, `addressee_id` — получателя. Уникальный индекс на неупорядоченную пару исключает вторую запись для той же пары. Ограничение `CHECK` запрещает дружбу с собой. |

У заявки есть два статуса. `PENDING` означает, что получатель ещё не подтвердил заявку. `CONFIRMED` означает, что дружба действует для обоих пользователей. Текущий REST-метод добавления в друзья сразу устанавливает `CONFIRMED`. Схема также позволяет сохранить заявку как `PENDING` и подтвердить её отдельной операцией.

В каждом столбце хранится одно значение. В таблицах связей запись определяется парой ключей. Статус зависит от всей пары участников. Названия жанров хранятся в справочнике `genres`, а число лайков вычисляется запросом.

## Примеры запросов

### Фильмы и пользователи

```sql
SELECT id, name, description, release_date, duration, mpa_code
FROM films
ORDER BY id;

SELECT id, email, login, name, birthday
FROM users
ORDER BY id;
```

Чтобы получить конкретный фильм или пользователя, перед `ORDER BY` добавляется `WHERE id = $1`. Жанры фильма можно получить отдельной выборкой.

```sql
SELECT g.code, g.name
FROM film_genres AS fg
JOIN genres AS g ON g.code = fg.genre_code
WHERE fg.film_id = $1
ORDER BY g.name;
```

### Лайки и топ N фильмов

В запросах добавления и удаления `$1` — идентификатор фильма, `$2` — идентификатор пользователя. Повторное добавление той же пары сохраняет один лайк.

```sql
INSERT INTO likes (film_id, user_id)
VALUES ($1, $2)
ON CONFLICT (film_id, user_id) DO NOTHING;

DELETE FROM likes
WHERE film_id = $1 AND user_id = $2;
```

В рейтинге `$1` — количество фильмов. Для запроса без параметра `count` приложение передаёт 10. `LEFT JOIN` сохраняет фильмы без лайков, а `COUNT(l.user_id)` даёт им ноль. При равном счёте порядок определяется по ID фильма.

```sql
SELECT f.id, f.name, f.description, f.release_date, f.duration, f.mpa_code,
       COUNT(l.user_id) AS like_count
FROM films AS f
LEFT JOIN likes AS l ON l.film_id = f.id
GROUP BY f.id
ORDER BY like_count DESC, f.id
LIMIT $1;
```

### Заявка, подтверждение и удаление дружбы

`$1` — автор заявки, `$2` — получатель. При подтверждении приложение сверяет `$2` с ID пользователя, выполняющего действие. При удалении идентификаторы можно передать в любом порядке.

```sql
INSERT INTO friendships (requester_id, addressee_id, status)
VALUES ($1, $2, 'PENDING')
ON CONFLICT DO NOTHING;

UPDATE friendships
SET status = 'CONFIRMED'
WHERE requester_id = $1
  AND addressee_id = $2
  AND status = 'PENDING';

DELETE FROM friendships
WHERE (requester_id = $1 AND addressee_id = $2)
   OR (requester_id = $2 AND addressee_id = $1);
```

Для текущего сценария мгновенной дружбы можно сразу записать `CONFIRMED`, включая случай существующей заявки в обратном направлении.

```sql
INSERT INTO friendships (requester_id, addressee_id, status)
VALUES ($1, $2, 'CONFIRMED')
ON CONFLICT (LEAST(requester_id, addressee_id), GREATEST(requester_id, addressee_id))
DO UPDATE SET status = EXCLUDED.status;
```

### Друзья пользователя и общие друзья

В первой выборке `$1` — пользователь, чей список друзей нужен.

```sql
SELECT u.id, u.email, u.login, u.name, u.birthday
FROM friendships AS f
JOIN users AS u ON u.id = CASE
    WHEN f.requester_id = $1 THEN f.addressee_id
    ELSE f.requester_id
END
WHERE f.status = 'CONFIRMED'
  AND (f.requester_id = $1 OR f.addressee_id = $1)
ORDER BY u.id;
```

Для общих друзей запрос приводит каждую подтверждённую пару к двум направлениям. Затем он соединяет списки пользователей `$1` и `$2` по совпадающим ID друзей.

```sql
WITH confirmed_friends AS (
    SELECT requester_id AS user_id, addressee_id AS friend_id
    FROM friendships
    WHERE status = 'CONFIRMED'
    UNION ALL
    SELECT addressee_id AS user_id, requester_id AS friend_id
    FROM friendships
    WHERE status = 'CONFIRMED'
)
SELECT u.id, u.email, u.login, u.name, u.birthday
FROM confirmed_friends AS first_user
JOIN confirmed_friends AS second_user ON second_user.friend_id = first_user.friend_id
JOIN users AS u ON u.id = first_user.friend_id
WHERE first_user.user_id = $1
  AND second_user.user_id = $2
ORDER BY u.id;
```
