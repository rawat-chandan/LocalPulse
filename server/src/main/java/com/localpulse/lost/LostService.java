package com.localpulse.lost;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.localpulse.auth.AccountService;
import com.localpulse.auth.Role;
import com.localpulse.common.ApiException;
import com.localpulse.common.RateLimiter;
import com.localpulse.live.LiveEvent;
import com.localpulse.network.NetworkService;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Lost and found posts, one list per line. People talk through the app, because phone numbers are only
 * stored as a hash and could not be shared even if somebody wanted to.
 */
@Service
public class LostService {

    public enum Kind {
        LOST, FOUND
    }

    public enum Category {
        BAG, PHONE, WALLET, DOCUMENTS, KEYS, UMBRELLA, OTHER
    }

    /**
     * @param messages messages waiting for the viewer in conversations about this item, their own not included
     * @param matches  for the viewer's own posts: opposite posts that could be the same thing
     */
    public record Item(UUID id, Kind kind, Category category, String lineId, String stationId, Integer coach,
            LocalDate happenedOn, String description, Instant createdAt, boolean mine, int messages, int matches) {
    }

    public record Message(boolean mine, String body, Instant at) {
    }

    public record Chat(UUID id, List<Message> messages) {
    }

    private record Owned(UUID userId, String lineId, boolean open) {
    }

    private static final Duration LIFETIME = Duration.ofDays(14);

    private final JdbcClient jdbc;
    private final NetworkService network;
    private final AccountService accounts;
    private final RateLimiter limiter;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    public LostService(JdbcClient jdbc, NetworkService network, AccountService accounts, RateLimiter limiter,
            ApplicationEventPublisher events, Clock clock) {
        this.jdbc = jdbc;
        this.network = network;
        this.accounts = accounts;
        this.limiter = limiter;
        this.events = events;
        this.clock = clock;
    }

    @Transactional
    public Item post(UUID userId, NewItem input) {
        accounts.get(userId);
        limiter.check("lost:" + userId, 5, Duration.ofDays(1));
        network.requireOnLine(input.lineId(), input.stationId());
        LocalDate today = LocalDate.now(clock);
        if (input.happenedOn().isAfter(today) || input.happenedOn().isBefore(today.minusDays(LIFETIME.toDays()))) {
            throw ApiException.badRequest("Pick a day in the last two weeks.");
        }
        UUID id = UUID.randomUUID();
        jdbc.sql("""
                insert into lost_item (id, user_id, kind, category, line_id, station_id, coach, happened_on,
                                       description, created_at)
                values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """)
                .params(id, userId, input.kind().name(), input.category().name(), input.lineId(), input.stationId(),
                        input.coach(), input.happenedOn(), input.description().strip(),
                        Timestamp.from(clock.instant()))
                .update();
        events.publishEvent(new LiveEvent(input.lineId(), "lost"));
        return items(input.lineId(), userId).stream().filter(item -> item.id().equals(id)).findFirst().orElseThrow();
    }

    /** Open posts on a line, newest first. A match is the opposite kind, same category, at most 3 days apart. */
    @Transactional(readOnly = true)
    public List<Item> items(String lineId, UUID viewer) {
        return jdbc.sql("""
                select i.id, i.kind, i.category, i.line_id, i.station_id, i.coach, i.happened_on, i.description,
                       i.created_at, coalesce(i.user_id = :viewer, false) as mine,
                       (select count(*) from lost_message m join lost_chat c on c.id = m.chat_id
                        where c.item_id = i.id and ((i.user_id = :viewer and not m.from_owner)
                                                    or (c.user_id = :viewer and m.from_owner))) as messages,
                       (select count(*) from lost_item o
                        where i.user_id = :viewer and o.user_id <> :viewer and o.kind <> i.kind
                          and o.category = i.category and o.line_id = i.line_id and o.returned_at is null
                          and o.created_at > :since and abs(o.happened_on - i.happened_on) <= 3) as matches
                from lost_item i
                where i.line_id = :line and i.returned_at is null and i.created_at > :since
                order by i.created_at desc limit 100
                """)
                .param("viewer", viewer, java.sql.Types.OTHER).param("line", lineId)
                .param("since", Timestamp.from(clock.instant().minus(LIFETIME)))
                .query(Item.class).list();
    }

    @Transactional
    public void returned(UUID userId, UUID itemId) {
        Owned item = item(itemId);
        if (!item.userId().equals(userId) && accounts.get(userId).getRole() != Role.MODERATOR) {
            throw ApiException.notFound("Item not found.");
        }
        jdbc.sql("update lost_item set returned_at = ? where id = ? and returned_at is null")
                .params(Timestamp.from(clock.instant()), itemId).update();
        events.publishEvent(new LiveEvent(item.lineId(), "lost"));
    }

    /** The owner sees every conversation about the item, anyone else only their own. */
    @Transactional(readOnly = true)
    public List<Chat> chats(UUID userId, UUID itemId) {
        boolean owner = item(itemId).userId().equals(userId);
        Map<UUID, List<Message>> chats = new LinkedHashMap<>();
        jdbc.sql("""
                select c.id, m.from_owner, m.body, m.created_at from lost_chat c join lost_message m on m.chat_id = c.id
                where c.item_id = ? and (? or c.user_id = ?) order by m.created_at
                """)
                .params(itemId, owner, userId)
                .query(rs -> {
                    chats.computeIfAbsent(rs.getObject("id", UUID.class), id -> new ArrayList<>())
                            .add(new Message(rs.getBoolean("from_owner") == owner, rs.getString("body"),
                                    rs.getTimestamp("created_at").toInstant()));
                });
        return chats.entrySet().stream().map(chat -> new Chat(chat.getKey(), chat.getValue())).toList();
    }

    /** Anyone can write to the owner. The owner can only answer people who wrote first. */
    @Transactional
    public List<Chat> write(UUID userId, UUID itemId, UUID chatId, String body) {
        accounts.get(userId);
        limiter.check("lost-message:" + userId, 20, Duration.ofMinutes(10));
        Owned item = item(itemId);
        if (!item.open()) {
            throw ApiException.conflict("This post is closed.");
        }
        boolean owner = item.userId().equals(userId);
        UUID chat = owner ? answered(itemId, chatId) : ownChat(itemId, userId);
        jdbc.sql("insert into lost_message (id, chat_id, from_owner, body, created_at) values (?, ?, ?, ?, ?)")
                .params(UUID.randomUUID(), chat, owner, body.strip(), Timestamp.from(clock.instant())).update();
        events.publishEvent(new LiveEvent(item.lineId(), "lost"));
        return chats(userId, itemId);
    }

    private UUID answered(UUID itemId, UUID chatId) {
        return jdbc.sql("select id from lost_chat where id = :chat and item_id = :item")
                .param("chat", chatId, java.sql.Types.OTHER).param("item", itemId).query(UUID.class).optional()
                .orElseThrow(() -> ApiException.badRequest("Pick a conversation to answer."));
    }

    private UUID ownChat(UUID itemId, UUID userId) {
        jdbc.sql("insert into lost_chat (id, item_id, user_id) values (?, ?, ?) on conflict (item_id, user_id) do nothing")
                .params(UUID.randomUUID(), itemId, userId).update();
        return jdbc.sql("select id from lost_chat where item_id = ? and user_id = ?")
                .params(itemId, userId).query(UUID.class).single();
    }

    private Owned item(UUID id) {
        return jdbc.sql("""
                select user_id, line_id, returned_at is null and created_at > ? as open from lost_item where id = ?
                """)
                .params(Timestamp.from(clock.instant().minus(LIFETIME)), id).query(Owned.class).optional()
                .orElseThrow(() -> ApiException.notFound("Item not found."));
    }
}
