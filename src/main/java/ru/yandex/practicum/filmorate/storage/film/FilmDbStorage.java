package ru.yandex.practicum.filmorate.storage.film;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;
import ru.yandex.practicum.filmorate.exception.NotFoundException;
import ru.yandex.practicum.filmorate.model.Film;
import ru.yandex.practicum.filmorate.model.Genre;
import ru.yandex.practicum.filmorate.model.MpaRating;
import ru.yandex.practicum.filmorate.storage.CatalogStorage;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Repository
@RequiredArgsConstructor
public class FilmDbStorage implements FilmStorage {
    private static final String SELECT_FILMS = """
            SELECT f.*, m.name AS rating, g.id AS genre_id, g.name AS genre_name
            FROM films f
            LEFT JOIN mpa_ratings m ON m.id = f.mpa_id
            LEFT JOIN film_genres fg ON fg.film_id = f.id
            LEFT JOIN genres g ON g.id = fg.genre_id
            """;

    private final JdbcTemplate jdbc;
    private final CatalogStorage catalog;

    @Override
    @Transactional
    public Film create(Film film) {
        Integer rating = validateReferences(film);
        String sql = """
                INSERT INTO films (name, description, release_date, duration, mpa_id)
                VALUES (?, ?, ?, ?, ?)
                """;
        GeneratedKeyHolder keys = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            PreparedStatement statement = connection.prepareStatement(sql, new String[]{"ID"});
            statement.setString(1, film.getName());
            statement.setString(2, film.getDescription());
            statement.setObject(3, film.getReleaseDate());
            statement.setInt(4, film.getDuration());
            statement.setObject(5, rating);
            return statement;
        }, keys);
        Number key = keys.getKey();
        if (key == null) {
            throw new IllegalStateException("База данных не вернула ID фильма");
        }
        long id = key.longValue();
        saveGenres(id, film);
        return findById(id);
    }

    @Override
    @Transactional
    public Film update(Film film) {
        Integer rating = validateReferences(film);
        int updated = jdbc.update("""
                UPDATE films SET name = ?, description = ?, release_date = ?, duration = ?, mpa_id = ?
                WHERE id = ?
                """, film.getName(), film.getDescription(), film.getReleaseDate(),
                film.getDuration(), rating, film.getId());
        if (updated == 0) {
            throw new NotFoundException("Фильм не найден " + film.getId());
        }
        jdbc.update("DELETE FROM film_genres WHERE film_id = ?", film.getId());
        saveGenres(film.getId(), film);
        return findById(film.getId());
    }

    private Integer validateReferences(Film film) {
        if (!film.getGenres().isEmpty()) {
            Set<Integer> ids = catalog.findGenres().stream().map(Genre::id).collect(Collectors.toSet());
            for (Genre genre : film.getGenres()) {
                if (!ids.contains(genre.id())) {
                    throw new NotFoundException("Жанр не найден " + genre.id());
                }
            }
        }
        return film.getMpa() == null ? null : catalog.findRating(film.getMpa().id()).id();
    }

    private void saveGenres(long id, Film film) {
        List<Object[]> rows = film.getGenres().stream().map(Genre::id).distinct()
                .map(genreId -> new Object[]{id, genreId}).toList();
        if (!rows.isEmpty()) {
            jdbc.batchUpdate("INSERT INTO film_genres (film_id, genre_id) VALUES (?, ?)", rows);
        }
    }

    @Override
    public Film findById(long id) {
        return jdbc.query(SELECT_FILMS + "WHERE f.id = ? ORDER BY g.id", this::readFilms, id)
                .stream().findFirst().orElseThrow(() -> new NotFoundException("Фильм не найден " + id));
    }

    @Override
    public List<Film> findAll() {
        return jdbc.query(SELECT_FILMS + "ORDER BY f.id, g.id", this::readFilms);
    }

    @Override
    public List<Film> findPopular(int count) {
        // Ограничиваем число фильмов до соединения с жанрами.
        return jdbc.query(SELECT_FILMS + """
                JOIN (
                    SELECT f2.id, COUNT(l.user_id) AS votes
                    FROM films f2 LEFT JOIN likes l ON l.film_id = f2.id
                    GROUP BY f2.id ORDER BY votes DESC, f2.id LIMIT ?
                ) top_films ON top_films.id = f.id
                WHERE ? > 0
                ORDER BY top_films.votes DESC, f.id, g.id
                """, this::readFilms, count, count);
    }

    private List<Film> readFilms(ResultSet rs) throws SQLException {
        Map<Long, Film> films = new LinkedHashMap<>();
        while (rs.next()) {
            long id = rs.getLong("id");
            Film film = films.get(id);
            if (film == null) {
                film = new Film();
                film.setId(id);
                film.setName(rs.getString("name"));
                film.setDescription(rs.getString("description"));
                film.setReleaseDate(rs.getObject("release_date", LocalDate.class));
                film.setDuration(rs.getInt("duration"));
                if (rs.getObject("mpa_id") != null) {
                    film.setMpa(new MpaRating(rs.getInt("mpa_id"), rs.getString("rating")));
                }
                films.put(id, film);
            }
            if (rs.getObject("genre_id") != null) {
                film.getGenres().add(new Genre(rs.getInt("genre_id"), rs.getString("genre_name")));
            }
        }
        return List.copyOf(films.values());
    }

    @Override
    public void delete(long id) {
        if (jdbc.update("DELETE FROM films WHERE id = ?", id) == 0) {
            throw new NotFoundException("Фильм не найден " + id);
        }
    }

    @Override
    public void addLike(long id, long userId) {
        jdbc.update("MERGE INTO likes (film_id, user_id) VALUES (?, ?)", id, userId);
    }

    @Override
    public void removeLike(long id, long userId) {
        jdbc.update("DELETE FROM likes WHERE film_id = ? AND user_id = ?", id, userId);
    }
}
