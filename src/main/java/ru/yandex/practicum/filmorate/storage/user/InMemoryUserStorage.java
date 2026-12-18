package ru.yandex.practicum.filmorate.storage.user;

import org.springframework.stereotype.Component;
import ru.yandex.practicum.filmorate.exception.NotFoundException;
import ru.yandex.practicum.filmorate.model.FriendshipStatus;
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
        users.values().forEach(user -> user.getFriends().remove(id));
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

    @Override
    public synchronized void addFriend(long id, long friendId) {
        User user = findById(id);
        User friend = findById(friendId);
        if (friend.getFriends().containsKey(id)) {
            user.getFriends().put(friendId, FriendshipStatus.CONFIRMED);
            friend.getFriends().put(id, FriendshipStatus.CONFIRMED);
        } else {
            user.getFriends().put(friendId, FriendshipStatus.PENDING);
        }
    }

    @Override
    public synchronized void removeFriend(long id, long friendId) {
        User user = findById(id);
        User friend = findById(friendId);
        user.getFriends().remove(friendId);
        if (friend.getFriends().containsKey(id)) {
            friend.getFriends().put(id, FriendshipStatus.PENDING);
        }
    }

    @Override
    public synchronized List<User> findFriends(long id) {
        return findById(id).getFriends().keySet().stream().map(this::findById).toList();
    }

    @Override
    public synchronized List<User> findCommonFriends(long id, long otherId) {
        User other = findById(otherId);
        return findFriends(id).stream().filter(user -> other.getFriends().containsKey(user.getId())).toList();
    }
}
