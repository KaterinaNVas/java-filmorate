package ru.yandex.practicum.filmorate.storage.user;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;
import ru.yandex.practicum.filmorate.exception.NotFoundException;
import ru.yandex.practicum.filmorate.model.FriendshipStatus;
import ru.yandex.practicum.filmorate.model.User;

import java.sql.PreparedStatement;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Repository
public class UserDbStorage implements UserStorage {
    private static final String SELECT_USERS = """
            SELECT u.*, fs.addressee_id, fs.status
            FROM users u LEFT JOIN friendship_status fs ON fs.requester_id = u.id
            """;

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
        return queryUsers("WHERE u.id = ?", id).stream().findFirst()
                .orElseThrow(() -> new NotFoundException("Пользователь не найден " + id));
    }

    @Override
    public List<User> findAll() {
        return queryUsers("");
    }

    private List<User> queryUsers(String filter, Object... params) {
        String sql = SELECT_USERS + filter + " ORDER BY u.id, fs.addressee_id";
        return jdbcTemplate.query(sql, rs -> {
            Map<Long, User> users = new LinkedHashMap<>();
            while (rs.next()) {
                long id = rs.getLong("id");
                User user = users.get(id);
                if (user == null) {
                    user = userMapper.mapRow(rs, rs.getRow() - 1);
                    users.put(id, user);
                }
                Long friendId = rs.getObject("addressee_id", Long.class);
                if (friendId != null) {
                    user.getFriends().put(friendId, FriendshipStatus.valueOf(rs.getString("status")));
                }
            }
            return List.copyOf(users.values());
        }, params);
    }

    @Override
    public void delete(long id) {
        if (jdbcTemplate.update("DELETE FROM users WHERE id = ?", id) == 0) {
            throw new NotFoundException("Пользователь не найден " + id);
        }
    }

    @Override
    public void addFriend(long id, long friendId) {
        jdbcTemplate.update("""
                MERGE INTO friendships f
                USING (VALUES (CAST(? AS BIGINT), CAST(? AS BIGINT))) AS r(sender, recipient)
                ON f.pair_low = LEAST(r.sender, r.recipient)
                   AND f.pair_high = GREATEST(r.sender, r.recipient)
                WHEN MATCHED AND f.requester_id = r.recipient THEN UPDATE SET status = 'CONFIRMED'
                WHEN NOT MATCHED THEN INSERT (requester_id, addressee_id) VALUES (r.sender, r.recipient)
                """, id, friendId);
    }

    @Override
    @Transactional
    public void removeFriend(long id, long friendId) {
        jdbcTemplate.update("""
                DELETE FROM friendships
                WHERE requester_id = ? AND addressee_id = ? AND status = 'PENDING'
                """, id, friendId);
        // У второй стороны остаётся исходящая заявка.
        jdbcTemplate.update("""
                UPDATE friendships SET requester_id = ?, addressee_id = ?, status = 'PENDING'
                WHERE pair_low = ? AND pair_high = ? AND status = 'CONFIRMED'
                """, friendId, id, Math.min(id, friendId), Math.max(id, friendId));
    }

    @Override
    public List<User> findFriends(long id) {
        return queryUsers("JOIN friendship_status f ON f.addressee_id = u.id WHERE f.requester_id = ?", id);
    }

    @Override
    public List<User> findCommonFriends(long id, long otherId) {
        return queryUsers("""
                JOIN friendship_status a ON a.addressee_id = u.id
                JOIN friendship_status b ON b.addressee_id = u.id
                WHERE a.requester_id = ? AND b.requester_id = ?
                """, id, otherId);
    }
}
