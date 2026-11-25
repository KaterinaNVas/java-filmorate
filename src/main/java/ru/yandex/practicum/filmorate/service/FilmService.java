package ru.yandex.practicum.filmorate.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import ru.yandex.practicum.filmorate.exception.ConditionsNotMetException;
import ru.yandex.practicum.filmorate.exception.ValidationException;
import ru.yandex.practicum.filmorate.model.Film;
import ru.yandex.practicum.filmorate.storage.film.FilmStorage;
import ru.yandex.practicum.filmorate.storage.user.UserStorage;

import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;

@Slf4j
@Service
public class FilmService {

    private static final LocalDate FIRST_FILM_RELEASE_DATE = LocalDate.of(1895, 12, 28);

    private final FilmStorage filmStorage;
    private final UserStorage userStorage;

    @Autowired
    public FilmService(FilmStorage filmStorage, UserStorage userStorage) {
        this.filmStorage = filmStorage;
        this.userStorage = userStorage;
    }

    public List<Film> findAll() {
        return filmStorage.findAll();
    }

    public Film findById(long id) {
        return filmStorage.findById(id);
    }

    public Film create(Film film) {
        validateFilm(film);
        Film created = filmStorage.create(film);
        log.debug("Создан объект с id={}", created.getId());
        return created;
    }

    public synchronized Film update(Film film) {
        if (film.getId() == null) {
            throw new ConditionsNotMetException("Id должен быть указан");
        }
        findById(film.getId());
        validateFilm(film);
        Film updated = filmStorage.update(film);
        log.debug("Обновлён объект с id={}", updated.getId());
        return updated;
    }

    public synchronized void addLike(long id, long userId) {
        Film film = findById(id);
        userStorage.findById(userId);
        film.getLikes().add(userId);
        log.debug("Пользователь {} поставил лайк фильму {}", userId, id);
    }

    public synchronized void removeLike(long id, long userId) {
        Film film = findById(id);
        userStorage.findById(userId);
        film.getLikes().remove(userId);
        log.debug("Пользователь {} удалил лайк у фильма {}", userId, id);
    }

    public synchronized List<Film> findPopular(int count) {
        if (count < 0) {
            throw new ValidationException("Количество фильмов не может быть отрицательным");
        }
        return filmStorage.findAll().stream()
                .sorted(Comparator.comparingInt((Film film) -> film.getLikes().size())
                        .reversed()
                        .thenComparing(Film::getId))
                .limit(count)
                .toList();
    }

    private void validateFilm(Film film) {
        if (film.getName() == null || film.getName().isBlank()) {
            log.warn("Ошибка валидации фильма: название не указано");
            throw new ValidationException("Название фильма не может быть пустым");
        }

        if (film.getDescription() != null && film.getDescription().length() > 200) {
            log.warn("Ошибка валидации фильма: описание длиннее 200 символов");
            throw new ValidationException("Длина описания должна быть не больше 200 символов");
        }

        if (film.getReleaseDate() == null) {
            log.warn("Ошибка валидации фильма: дата выхода не указана");
            throw new ValidationException("Дата выхода фильма должна быть указана");
        }

        if (film.getReleaseDate().isBefore(FIRST_FILM_RELEASE_DATE)) {
            log.warn("Ошибка валидации фильма: дата выхода раньше {}", FIRST_FILM_RELEASE_DATE);
            throw new ValidationException("Дата выхода фильма должна быть не раньше 28 декабря 1895 года");
        }

        if (film.getDuration() == null || film.getDuration() <= 0) {
            log.warn("Ошибка валидации фильма: продолжительность не указана " + "или неположительна");
            throw new ValidationException("Продолжительность фильма должна быть положительным числом");
        }
    }
}
