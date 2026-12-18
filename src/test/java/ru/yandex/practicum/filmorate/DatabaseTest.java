package ru.yandex.practicum.filmorate;

import lombok.RequiredArgsConstructor;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.jdbc.JdbcTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import ru.yandex.practicum.filmorate.exception.NotFoundException;
import ru.yandex.practicum.filmorate.model.Film;
import ru.yandex.practicum.filmorate.model.FriendshipStatus;
import ru.yandex.practicum.filmorate.model.Genre;
import ru.yandex.practicum.filmorate.model.MpaRating;
import ru.yandex.practicum.filmorate.model.User;
import ru.yandex.practicum.filmorate.storage.CatalogStorage;
import ru.yandex.practicum.filmorate.storage.film.FilmDbStorage;
import ru.yandex.practicum.filmorate.storage.user.InMemoryUserStorage;
import ru.yandex.practicum.filmorate.storage.user.UserDbStorage;
import ru.yandex.practicum.filmorate.storage.user.UserStorage;

import java.time.LocalDate;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@JdbcTest
@AutoConfigureTestDatabase
@Import({UserDbStorage.class, FilmDbStorage.class, CatalogStorage.class})
@RequiredArgsConstructor(onConstructor_ = @Autowired)
class DatabaseTest {
    private final UserDbStorage users;
    private final FilmDbStorage films;
    private final CatalogStorage catalog;
    private final JdbcTemplate jdbc;

    @Test
    void userCrud() {
        User user = createUser("anna");
        assertThat(users.findAll()).containsExactly(user);
        user.setName("Анна");
        users.update(user);
        assertThat(users.findById(user.getId())).isEqualTo(user);
        users.delete(user.getId());
        assertThat(users.findAll()).isEmpty();
        assertThatThrownBy(() -> users.findById(user.getId())).isInstanceOf(NotFoundException.class);
    }

    @Test
    void friendshipIsDirectedAndConfirmedByReverseRequest() {
        long a = createUser("anna").getId();
        long b = createUser("boris").getId();
        User third = createUser("vera");
        users.addFriend(a, b);
        users.addFriend(a, b);
        assertThat(users.findFriends(a)).containsExactly(users.findById(b));
        assertThat(users.findFriends(b)).isEmpty();
        assertThat(status(a, b)).isEqualTo("PENDING");
        users.addFriend(b, a);
        assertThat(status(a, b)).isEqualTo("CONFIRMED");
        assertThat(status(b, a)).isEqualTo("CONFIRMED");
        users.removeFriend(a, b);
        assertThat(users.findFriends(a)).isEmpty();
        assertThat(status(b, a)).isEqualTo("PENDING");
        users.addFriend(a, third.getId());
        users.addFriend(b, third.getId());
        assertThat(users.findCommonFriends(a, b)).containsExactly(third);
        users.delete(third.getId());
        assertThat(users.findCommonFriends(a, b)).isEmpty();
    }

    @Test
    void bothStoragesConfirmAndCancelFriendshipTheSameWay() {
        for (UserStorage storage : List.of(users, new InMemoryUserStorage())) {
            long a = storage.create(newUser("alice")).getId();
            long b = storage.create(newUser("bob")).getId();
            storage.addFriend(b, a);
            storage.addFriend(b, a);
            assertThat(storage.findById(b).getFriends()).containsEntry(a, FriendshipStatus.PENDING);
            assertThat(storage.findById(a).getFriends()).isEmpty();
            storage.addFriend(a, b);
            storage.addFriend(b, a);
            assertThat(storage.findById(a).getFriends()).containsEntry(b, FriendshipStatus.CONFIRMED);
            assertThat(storage.findById(b).getFriends()).containsEntry(a, FriendshipStatus.CONFIRMED);
            assertThat(storage.findFriends(a)).extracting(User::getId).containsExactly(b);
            assertThat(storage.findFriends(b)).extracting(User::getId).containsExactly(a);
            storage.removeFriend(a, b);
            storage.removeFriend(a, b);
            assertThat(storage.findById(a).getFriends()).isEmpty();
            assertThat(storage.findById(b).getFriends()).containsEntry(a, FriendshipStatus.PENDING);
            storage.removeFriend(b, a);
            assertThat(storage.findFriends(a)).isEmpty();
            assertThat(storage.findFriends(b)).isEmpty();
        }
    }

    @Test
    void reverseRequestUpdatesExistingRow() {
        long a = createUser("alice").getId();
        long b = createUser("bob").getId();
        users.addFriend(a, b);
        users.addFriend(b, a);
        assertThat(jdbc.queryForList("SELECT status FROM friendships", String.class))
                .containsExactly("CONFIRMED");
        assertThat(users.findAll()).allSatisfy(user ->
                assertThat(user.getFriends().values()).containsExactly(FriendshipStatus.CONFIRMED));
    }

    @Test
    void zeroLimitReturnsNoFilmsEvenWithLikesAndSeveralGenres() {
        Film film = films.create(newFilm("Премьера"));
        films.addLike(film.getId(), createUser("alice").getId());
        assertThat(films.findPopular(0)).isEmpty();
        assertThat(films.findPopular(1)).containsExactly(film);
    }

    @Test
    void catalogNamesAndMissingIds() {
        assertThat(catalog.findRatings()).extracting(MpaRating::name)
                .containsExactly("G", "PG", "PG-13", "R", "NC-17");
        assertThat(catalog.findRating(3)).isEqualTo(new MpaRating(3, "PG-13"));
        assertThat(catalog.findGenres()).extracting(Genre::id).containsExactly(1, 2, 3, 4, 5, 6);
        assertThat(catalog.findGenre(1)).isEqualTo(new Genre(1, "Комедия"));
        assertThatThrownBy(() -> catalog.findGenre(99)).isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> catalog.findRating(99)).isInstanceOf(NotFoundException.class);
    }

    @Test
    void filmCrudAndGenreReplacement() {
        Film film = films.create(newFilm("Фильм"));
        assertThat(film.getGenres()).containsExactly(catalog.findGenre(1), catalog.findGenre(2));
        assertThat(films.findAll()).containsExactly(film);
        film.setGenres(Set.of());
        film.setMpa(new MpaRating(4, null));
        film.setName("Новое название");
        films.update(film);
        Film updated = films.findById(film.getId());
        assertThat(updated.getName()).isEqualTo(film.getName());
        assertThat(updated.getMpa()).isEqualTo(catalog.findRating(4));
        assertThat(updated.getGenres()).isEmpty();
        films.delete(film.getId());
        assertThatThrownBy(() -> films.findById(film.getId())).isInstanceOf(NotFoundException.class);
    }

    @Test
    void unknownReferencesLeaveFilmUnchanged() {
        Film stored = films.create(newFilm("Оригинал"));
        Film changed = newFilm("Изменение");
        changed.setId(stored.getId());
        changed.setGenres(Set.of(new Genre(99, null)));
        assertThatThrownBy(() -> films.update(changed)).isInstanceOf(NotFoundException.class);
        changed.setGenres(Set.of());
        changed.setMpa(new MpaRating(99, null));
        assertThatThrownBy(() -> films.create(changed)).isInstanceOf(NotFoundException.class);
        assertThat(films.findAll()).containsExactly(stored);
    }

    @Test
    void likesSurviveUpdateAndPopularityLimitPreservesGenres() {
        Film first = films.create(newFilm("Первый"));
        Film second = films.create(newFilm("Второй"));
        long userId = createUser("anna").getId();
        films.addLike(second.getId(), userId);
        films.addLike(second.getId(), userId);
        films.update(second);
        assertThat(films.findPopular(1)).containsExactly(second);
        films.removeLike(second.getId(), userId);
        assertThat(films.findPopular(2)).containsExactly(first, second);
        assertThat(films.findPopular(0)).isEmpty();
    }

    private String status(long from, long to) {
        return jdbc.queryForObject("SELECT status FROM friendship_status WHERE requester_id = ? AND addressee_id = ?",
                String.class, from, to);
    }

    private User createUser(String login) {
        return users.create(newUser(login));
    }

    private User newUser(String login) {
        User user = new User();
        user.setLogin(login);
        user.setEmail(login + "@example.org");
        user.setName(login);
        user.setBirthday(LocalDate.of(2000, 1, 1));
        return user;
    }

    private Film newFilm(String name) {
        Film film = new Film();
        film.setName(name);
        film.setDuration(90);
        film.setReleaseDate(LocalDate.of(2020, 1, 1));
        film.setMpa(new MpaRating(1, null));
        film.setGenres(Set.of(new Genre(2, null), new Genre(1, null), new Genre(1, "Дубликат")));
        return film;
    }
}
