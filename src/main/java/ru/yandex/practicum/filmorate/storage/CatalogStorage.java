package ru.yandex.practicum.filmorate.storage;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import ru.yandex.practicum.filmorate.exception.NotFoundException;
import ru.yandex.practicum.filmorate.model.Genre;
import ru.yandex.practicum.filmorate.model.MpaRating;

import java.util.List;

@Repository
@RequiredArgsConstructor
public class CatalogStorage {
    private final JdbcTemplate jdbc;

    public List<Genre> findGenres() {
        return jdbc.query("SELECT id, name FROM genres ORDER BY id",
                (rs, row) -> new Genre(rs.getInt("id"), rs.getString("name")));
    }

    public Genre findGenre(int id) {
        return jdbc.query("SELECT id, name FROM genres WHERE id = ?",
                (rs, row) -> new Genre(rs.getInt("id"), rs.getString("name")), id)
                .stream().findFirst()
                .orElseThrow(() -> new NotFoundException("Жанр не найден " + id));
    }

    public List<MpaRating> findRatings() {
        return jdbc.query("SELECT id, name FROM mpa_ratings ORDER BY id",
                (rs, row) -> new MpaRating(rs.getInt("id"), rs.getString("name")));
    }

    public MpaRating findRating(int id) {
        return jdbc.query("SELECT id, name FROM mpa_ratings WHERE id = ?",
                (rs, row) -> new MpaRating(rs.getInt("id"), rs.getString("name")), id)
                .stream().findFirst()
                .orElseThrow(() -> new NotFoundException("Рейтинг не найден " + id));
    }
}
