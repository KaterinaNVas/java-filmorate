package ru.yandex.practicum.filmorate.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import ru.yandex.practicum.filmorate.exception.ConditionsNotMetException;
import ru.yandex.practicum.filmorate.exception.ValidationException;
import ru.yandex.practicum.filmorate.model.FriendshipStatus;
import ru.yandex.practicum.filmorate.model.User;
import ru.yandex.practicum.filmorate.storage.user.UserStorage;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

@Slf4j
@Service
public class UserService {

    private final UserStorage userStorage;

    @Autowired
    public UserService(UserStorage userStorage) {
        this.userStorage = userStorage;
    }

    public List<User> findAll() {
        return userStorage.findAll();
    }

    public User findById(long id) {
        return userStorage.findById(id);
    }

    public User create(User user) {
        validateUser(user);
        setDefaultName(user);
        User created = userStorage.create(user);
        log.debug("Создан объект с id={}", created.getId());
        return created;
    }

    public synchronized User update(User user) {
        if (user.getId() == null) {
            throw new ConditionsNotMetException("Id должен быть указан");
        }
        findById(user.getId());
        validateUser(user);
        setDefaultName(user);
        User updated = userStorage.update(user);
        log.debug("Обновлён объект с id={}", updated.getId());
        return updated;
    }

    public synchronized void addFriend(long id, long friendId) {
        User user = findById(id);
        User friend = findById(friendId);
        if (id == friendId) {
            throw new ValidationException("Пользователь не может добавить себя в друзья");
        }
        user.getFriends().put(friendId, FriendshipStatus.CONFIRMED);
        friend.getFriends().put(id, FriendshipStatus.CONFIRMED);
        log.debug("Добавлена дружба между пользователями {} и {}", id, friendId);
    }

    public synchronized void removeFriend(long id, long friendId) {
        User user = findById(id);
        User friend = findById(friendId);
        user.getFriends().remove(friendId);
        friend.getFriends().remove(id);
        log.debug("Удалена дружба между пользователями {} и {}", id, friendId);
    }

    public synchronized List<User> findFriends(long id) {
        return confirmedFriendIds(findById(id))
                .map(userStorage::findById)
                .toList();
    }

    public synchronized List<User> findCommonFriends(long id, long otherId) {
        User user = findById(id);
        User other = findById(otherId);
        return confirmedFriendIds(user)
                .filter(friendId -> other.getFriends().get(friendId) == FriendshipStatus.CONFIRMED)
                .map(userStorage::findById)
                .toList();
    }

    private Stream<Long> confirmedFriendIds(User user) {
        return user.getFriends().entrySet().stream()
                .filter(entry -> entry.getValue() == FriendshipStatus.CONFIRMED)
                .map(Map.Entry::getKey);
    }

    private void validateUser(User user) {
        if (user.getEmail() == null || user.getEmail().isBlank()) {
            log.warn("Ошибка валидации пользователя: email не указан");
            throw new ValidationException("Email должен быть указан");
        }

        if (!user.getEmail().contains("@")) {
            log.warn("Ошибка валидации пользователя: email не содержит @");
            throw new ValidationException("Email должен содержать @");
        }

        if (user.getLogin() == null || user.getLogin().isBlank() || user.getLogin().matches("(?s).*\\s.*")) {
            log.warn("Ошибка валидации пользователя: логин пустой или содержит пробельные символы");
            throw new ValidationException("Логин не может быть пустым или содержать пробельные символы");
        }

        if (user.getBirthday() == null) {
            log.warn("Ошибка валидации пользователя: дата рождения не указана");
            throw new ValidationException("Дата рождения должна быть указана");
        }

        if (user.getBirthday().isAfter(LocalDate.now())) {
            log.warn("Ошибка валидации пользователя: дата рождения в будущем");
            throw new ValidationException("Дата рождения не может быть в будущем");
        }
    }

    private void setDefaultName(User user) {
        if (user.getName() == null || user.getName().isBlank()) {
            user.setName(user.getLogin());
        }
    }
}
