package ru.yandex.practicum.filmorate.storage.user;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;
import ru.yandex.practicum.filmorate.exception.NotFoundException;
import ru.yandex.practicum.filmorate.model.User;

import java.sql.PreparedStatement;
import java.time.LocalDate;
import java.util.List;

@Repository
public class UserDbStorage implements UserStorage {
    private final JdbcTemplate jdbcTemplate;
    private final RowMapper<User> userMapper = (rs, rowNum) -> {
        User user = new User();
        user.setId(rs.getLong("id"));
        user.setLogin(rs.getString("login"));
        user.setEmail(rs.getString("email"));
        user.setBirthday(rs.getObject("birthday", LocalDate.class));
        user.setName(rs.getString("name"));
        return user;
    };

    public UserDbStorage(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public User create(User user) {
        String sql = """
                INSERT INTO users (email, login, name, birthday)
                VALUES (?, ?, ?, ?)
                """;
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbcTemplate.update(connection -> {
            PreparedStatement statement =
                    connection.prepareStatement(sql, new String[]{"ID"});
            statement.setString(1, user.getEmail());
            statement.setString(2, user.getLogin());
            statement.setString(3, user.getName());
            statement.setObject(4, user.getBirthday());
            return statement;
        }, keyHolder);
        Number id = keyHolder.getKey();
        if (id == null) {
            throw new IllegalStateException("База данных не вернула ID пользователя");
        }

        user.setId(id.longValue());
        return user;
    }

    @Override
    public User update(User user) {
        String sql = "UPDATE users SET email = ?, login = ?, name = ?, birthday = ? WHERE id = ?";
        if (jdbcTemplate.update(sql, user.getEmail(), user.getLogin(), user.getName(),
                user.getBirthday(), user.getId()) == 0) {
            throw new NotFoundException("Пользователь не найден " + user.getId());
        }
        return findById(user.getId());
    }

    @Override
    public User findById(long id) {
        String sql = """
                SELECT id, email, login, name, birthday
                FROM users
                WHERE id = ?
                """;

        return jdbcTemplate.query(sql, userMapper, id)
                .stream()
                .findFirst()
                .orElseThrow(() -> new NotFoundException("Пользователь не найден " + id));
    }

    @Override
    public List<User> findAll() {
        String sql = """
            SELECT id, email, login, name, birthday
            FROM users
            ORDER BY id
            """;
        return jdbcTemplate.query(sql, userMapper);
    }

    @Override
    public void delete(long id) {
        if (jdbcTemplate.update("DELETE FROM users WHERE id = ?", id) == 0) {
            throw new NotFoundException("Пользователь не найден " + id);
        }
    }

    @Override
    public void addFriend(long id, long friendId) {
        jdbcTemplate.update("MERGE INTO friendships (requester_id, addressee_id) VALUES (?, ?)", id, friendId);
    }

    @Override
    public void removeFriend(long id, long friendId) {
        jdbcTemplate.update("DELETE FROM friendships WHERE requester_id = ? AND addressee_id = ?", id, friendId);
    }

    @Override
    public List<User> findFriends(long id) {
        return jdbcTemplate.query("""
                SELECT u.* FROM users u
                JOIN friendships f ON f.addressee_id = u.id
                WHERE f.requester_id = ? ORDER BY u.id
                """, userMapper, id);
    }

    @Override
    public List<User> findCommonFriends(long id, long otherId) {
        return jdbcTemplate.query("""
                SELECT u.* FROM users u
                JOIN friendships a ON a.addressee_id = u.id
                JOIN friendships b ON b.addressee_id = u.id
                WHERE a.requester_id = ? AND b.requester_id = ? ORDER BY u.id
                """, userMapper, id, otherId);
    }
}
