package ru.yandex.practicum.filmorate.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import ru.yandex.practicum.filmorate.exception.ConditionsNotMetException;
import ru.yandex.practicum.filmorate.exception.ValidationException;
import ru.yandex.practicum.filmorate.model.User;
import ru.yandex.practicum.filmorate.storage.user.UserStorage;

import java.util.List;

@Slf4j
@Service
public class UserService {

    private final UserStorage userStorage;

    @Autowired
    public UserService(@Qualifier("userDbStorage") UserStorage userStorage) {
        this.userStorage = userStorage;
    }

    public List<User> findAll() {
        return userStorage.findAll();
    }

    public User findById(long id) {
        return userStorage.findById(id);
    }

    public User create(User user) {
        setDefaultName(user);
        User created = userStorage.create(user);
        log.debug("Создан объект с id={}", created.getId());
        return created;
    }

    public User update(User user) {
        if (user.getId() == null) {
            throw new ConditionsNotMetException("Id должен быть указан");
        }
        findById(user.getId());
        setDefaultName(user);
        User updated = userStorage.update(user);
        log.debug("Обновлён объект с id={}", updated.getId());
        return updated;
    }

    public void addFriend(long id, long friendId) {
        findById(id);
        findById(friendId);
        if (id == friendId) {
            throw new ValidationException("Пользователь не может добавить себя в друзья");
        }
        userStorage.addFriend(id, friendId);
    }

    public void removeFriend(long id, long friendId) {
        findById(id);
        findById(friendId);
        userStorage.removeFriend(id, friendId);
    }

    public List<User> findFriends(long id) {
        findById(id);
        return userStorage.findFriends(id);
    }

    public List<User> findCommonFriends(long id, long otherId) {
        findById(id);
        findById(otherId);
        return userStorage.findCommonFriends(id, otherId);
    }

    private void setDefaultName(User user) {
        if (user.getName() == null || user.getName().isBlank()) {
            user.setName(user.getLogin());
        }
    }
}
