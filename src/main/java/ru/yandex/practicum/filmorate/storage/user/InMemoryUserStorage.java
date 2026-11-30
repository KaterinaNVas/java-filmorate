package ru.yandex.practicum.filmorate.storage.user;

import org.springframework.stereotype.Component;
import ru.yandex.practicum.filmorate.exception.NotFoundException;
import ru.yandex.practicum.filmorate.model.User;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Component
public class InMemoryUserStorage implements UserStorage {

    private final Map<Long, User> users = new LinkedHashMap<>();
    private long currentId;

    @Override
    public synchronized User create(User user) {
        user.setId(++currentId);
        User stored = copy(user);
        users.put(stored.getId(), stored);
        return stored;
    }

    @Override
    public synchronized User update(User user) {
        User previous = findById(user.getId());
        User stored = copy(user);
        stored.getFriends().putAll(previous.getFriends());
        users.put(stored.getId(), stored);
        return stored;
    }

    @Override
    public synchronized User findById(long id) {
        User user = users.get(id);
        if (user == null) {
            throw new NotFoundException("Пользователь с id = " + id + " не найден");
        }
        return user;
    }

    @Override
    public synchronized List<User> findAll() {
        return List.copyOf(users.values());
    }

    @Override
    public synchronized void delete(long id) {
        findById(id);
        users.remove(id);
    }

    private User copy(User user) {
        User stored = new User();
        stored.setId(user.getId());
        stored.setEmail(user.getEmail());
        stored.setLogin(user.getLogin());
        stored.setName(user.getName());
        stored.setBirthday(user.getBirthday());
        return stored;
    }
}
