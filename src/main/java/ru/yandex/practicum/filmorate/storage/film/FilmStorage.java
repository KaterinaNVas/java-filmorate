package ru.yandex.practicum.filmorate.storage.film;

import ru.yandex.practicum.filmorate.model.Film;



import java.util.List;

public interface FilmStorage {
    Film create(Film film);

    Film update(Film film);

    Film findById(long id);

    List<Film> findAll();

    void delete(long id);

    void addLike(long id, long userId);

    void removeLike(long id, long userId);

    List<Film> findPopular(int count);
}
