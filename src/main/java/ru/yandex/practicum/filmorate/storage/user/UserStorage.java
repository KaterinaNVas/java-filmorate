package ru.yandex.practicum.filmorate.storage.user;

import ru.yandex.practicum.filmorate.model.User;



import java.util.List;

public interface UserStorage {
    User create(User user);

    User update(User user);

    User findById(long id);

    List<User> findAll();

    void delete(long id);

    void addFriend(long id, long friendId);

    void removeFriend(long id, long friendId);

    List<User> findFriends(long id);

    List<User> findCommonFriends(long id, long otherId);
}
