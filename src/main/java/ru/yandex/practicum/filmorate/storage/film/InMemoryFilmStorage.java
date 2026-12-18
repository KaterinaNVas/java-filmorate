package ru.yandex.practicum.filmorate.storage.film;

import org.springframework.stereotype.Component;
import ru.yandex.practicum.filmorate.exception.NotFoundException;
import ru.yandex.practicum.filmorate.model.Film;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

@Component
public class InMemoryFilmStorage implements FilmStorage {

    private final Map<Long, Film> films = new LinkedHashMap<>();
    private long currentId;

    @Override
    public synchronized Film create(Film film) {
        film.setId(++currentId);
        Film stored = copy(film);
        films.put(stored.getId(), stored);
        return stored;
    }

    @Override
    public synchronized Film update(Film film) {
        Film previous = findById(film.getId());
        Film stored = copy(film);
        stored.getLikes().addAll(previous.getLikes());
        films.put(stored.getId(), stored);
        return stored;
    }

    @Override
    public synchronized Film findById(long id) {
        Film film = films.get(id);
        if (film == null) {
            throw new NotFoundException("Фильм с id = " + id + " не найден");
        }
        return film;
    }

    @Override
    public synchronized List<Film> findAll() {
        return List.copyOf(films.values());
    }

    @Override
    public synchronized void delete(long id) {
        findById(id);
        films.remove(id);
    }

    private Film copy(Film film) {
        Film stored = new Film();
        stored.setId(film.getId());
        stored.setName(film.getName());
        stored.setDescription(film.getDescription());
        stored.setReleaseDate(film.getReleaseDate());
        stored.setDuration(film.getDuration());
        stored.setGenres(new LinkedHashSet<>(film.getGenres()));
        stored.setMpa(film.getMpa());
        return stored;
    }

    @Override
    public synchronized void addLike(long id, long userId) {
        findById(id).getLikes().add(userId);
    }

    @Override
    public synchronized void removeLike(long id, long userId) {
        findById(id).getLikes().remove(userId);
    }

    @Override
    public synchronized List<Film> findPopular(int count) {
        return findAll().stream()
                .sorted(Comparator.comparingInt((Film film) -> film.getLikes().size())
                        .reversed()
                        .thenComparing(Film::getId))
                .limit(count)
                .toList();
    }
}
